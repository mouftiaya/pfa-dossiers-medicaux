package ma.clinic.results.service;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

import ma.clinic.results.dto.ResultDtos.ComparisonRow;
import ma.clinic.results.dto.ResultDtos.EvolutionPoint;
import ma.clinic.results.dto.ResultDtos.EvolutionResponse;
import ma.clinic.results.dto.ResultDtos.ParameterDto;
import ma.clinic.results.dto.ResultDtos.PatientContextDto;
import ma.clinic.results.dto.ResultDtos.ResultDto;
import ma.clinic.results.dto.ResultDtos.ResultRequest;
import ma.clinic.results.dto.ResultDtos.UploadResponse;
import ma.clinic.results.dto.ResultDtos.ValueDto;
import ma.clinic.results.dto.ResultDtos.ValueInput;
import ma.clinic.results.extraction.TextExtractor;
import ma.clinic.results.extraction.ValueParser;
import ma.clinic.results.extraction.ValueParser.Extracted;
import ma.clinic.results.interpretation.Interpretation;
import ma.clinic.results.interpretation.PatientContext;
import ma.clinic.results.interpretation.Units;
import ma.clinic.results.interpretation.Units.UnitDef;
import ma.clinic.results.model.AnalysisParameter;
import ma.clinic.results.model.EntryMode;
import ma.clinic.results.model.LabResult;
import ma.clinic.results.model.LabValue;
import ma.clinic.results.client.NotificationClient;
import ma.clinic.results.client.NotificationClient.LabCriticalEvent;
import ma.clinic.results.model.ReviewStatus;
import ma.clinic.results.model.ValueFlag;
import ma.clinic.results.repository.AnalysisParameterRepository;
import ma.clinic.results.repository.LabResultRepository;
import ma.clinic.results.repository.LabValueRepository;
import ma.clinic.results.storage.FileStorage;
import org.springframework.core.io.Resource;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

@Service
public class ResultService {

    private final AnalysisParameterRepository parameters;
    private final LabResultRepository results;
    private final LabValueRepository values;
    private final FileStorage storage;
    private final List<TextExtractor> extractors;
    private final ValueParser parser;
    private final NotificationClient notifications;
    private final InterpretationService interpretation;

    public ResultService(AnalysisParameterRepository parameters, LabResultRepository results,
                         LabValueRepository values, FileStorage storage,
                         List<TextExtractor> extractors, ValueParser parser, NotificationClient notifications,
                         InterpretationService interpretation) {
        this.parameters = parameters;
        this.results = results;
        this.values = values;
        this.storage = storage;
        this.extractors = extractors;
        this.parser = parser;
        this.notifications = notifications;
        this.interpretation = interpretation;
    }

    // ---------- catalogue ----------

    @Transactional(readOnly = true)
    public List<ParameterDto> listParameters() {
        Map<Long, List<UnitDef>> defs = interpretation.unitDefs();
        return parameters.findByActiveTrueOrderByLabel().stream().map(p -> toDto(p, unitNames(p, defs))).toList();
    }

    // ---------- create ----------

    /** Manual entry: the assistant types the values (no file). */
    @Transactional
    public ResultDto createManual(ResultRequest request, String username) {
        checkNotInFuture(request.resultDate());
        LabResult result = newResult(request.patientId(), request.consultationId(), request.resultDate(),
                EntryMode.MANUAL, username);
        applyValues(result, request.values(), Map.of());
        return toDto(results.save(result), interpretation.forPatient(result.getPatientId()));
    }

    /** Upload of a PDF / image, then automatic extraction of the catalogue parameters found in it. */
    @Transactional
    public UploadResponse upload(Long patientId, Long consultationId, LocalDate resultDate,
                                 MultipartFile file, String username) {
        checkNotInFuture(resultDate);
        if (file.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "The file is empty");
        }
        byte[] data;
        try {
            data = file.getBytes();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        String contentType = FileStorage.detectContentType(data);
        if (contentType == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Unsupported file: use a PDF, PNG or JPEG");
        }

        LabResult result = newResult(patientId, consultationId, resultDate, EntryMode.MANUAL, username);
        result.setFileName(cleanFileName(file.getOriginalFilename()));
        result.setStoredFileName(storage.store(data, contentType));

        // Try to read the document, keep only the catalogue parameters found in it
        Optional<String> text = Optional.empty();
        for (TextExtractor extractor : extractors) {
            text = extractor.extract(data, contentType);
            if (text.isPresent()) {
                break;
            }
        }
        Map<Long, Extracted> found = text
                .map(t -> parser.parseDetailed(t, parameters.findByActiveTrueOrderByLabel()))
                .orElse(Map.of());

        String message;
        if (!found.isEmpty()) {
            result.setEntryMode(EntryMode.AI_EXTRACTED);
            Map<Long, AnalysisParameter> byId = parameters.findAllById(found.keySet()).stream()
                    .collect(Collectors.toMap(AnalysisParameter::getId, p -> p));
            Map<Long, List<UnitDef>> defs = interpretation.unitDefs();
            found.forEach((id, extracted) -> result.getValues()
                    .add(extractedValue(result, byId.get(id), extracted, defs.getOrDefault(id, List.of()))));
            long uncertain = found.values().stream().filter(e -> !e.notes().isEmpty()).count();
            message = found.size() + " value(s) extracted. Check them before submitting."
                    + (uncertain > 0 ? " " + uncertain + " value(s) need a closer look (unit or reference interval unclear)." : "");
        } else if (text.isPresent()) {
            message = "The document was read but no known parameter was found. Enter the values manually.";
        } else {
            message = "This document cannot be read automatically (scan or photo). Enter the values manually.";
        }
        LabResult saved = results.save(result);
        return new UploadResponse(toDto(saved, interpretation.forPatient(saved.getPatientId())),
                !found.isEmpty(), found.size(), message);
    }

    // ---------- read ----------

    @Transactional(readOnly = true)
    public ResultDto get(Long id) {
        LabResult result = find(id);
        return toDto(result, interpretation.forPatient(result.getPatientId()));
    }

    @Transactional(readOnly = true)
    public List<ResultDto> list(Long patientId) {
        InterpretationService.Interpreter interpreter = interpretation.forPatient(patientId);
        return results.findByPatientIdOrderByResultDateDescIdDesc(patientId).stream()
                .map(r -> toDto(r, interpreter)).toList();
    }

    public Resource loadFile(Long id) {
        String stored = findFileName(id);
        return storage.load(stored);
    }

    @Transactional(readOnly = true)
    public String fileDisplayName(Long id) {
        LabResult result = find(id);
        return result.getFileName() == null ? "result" : result.getFileName();
    }

    /** Name of the file on disk; its extension tells the real type (set from the file content at upload). */
    public String storedFileName(Long id) {
        return findFileName(id);
    }

    private String findFileName(Long id) {
        LabResult result = results.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Result not found"));
        if (result.getStoredFileName() == null) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "This result has no file");
        }
        return result.getStoredFileName();
    }

    // ---------- review workflow ----------

    /** The assistant (or the doctor) corrects or completes the values. Only while pending review. */
    @Transactional
    public ResultDto replaceValues(Long id, List<ValueInput> inputs) {
        LabResult result = find(id);
        requirePending(result);
        // What the laboratory printed (its reference interval) is kept when the person only corrects the value
        Map<Long, LabValue> previous = result.getValues().stream()
                .collect(Collectors.toMap(v -> v.getParameter().getId(), v -> v, (a, b) -> a));
        result.getValues().clear();
        results.flush(); // delete the old rows before inserting the new ones
        applyValues(result, inputs, previous);
        result.setReviewNote(null);
        return toDto(results.save(result), interpretation.forPatient(result.getPatientId()));
    }

    /** The doctor sends the result back with a note; it stays pending review. */
    @Transactional
    public ResultDto requestCorrection(Long id, String note) {
        LabResult result = find(id);
        requirePending(result);
        result.setReviewNote(note);
        return toDto(results.save(result), interpretation.forPatient(result.getPatientId()));
    }

    /** The doctor validates the result: from now on it can be used for history, graphs and AI. */
    @Transactional
    public ResultDto validate(Long id, String username) {
        LabResult result = find(id);
        requirePending(result);
        if (result.getValues().isEmpty()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Cannot validate a result without values");
        }
        // Only a TECHNICAL problem blocks the validation (impossible value, unsupported unit). A value outside a
        // reference interval, outside a target or even critical does not: the doctor decides, and a critical value
        // raises an alert after the validation.
        InterpretationService.Interpreter interpreter = interpretation.forPatient(result.getPatientId());
        for (LabValue v : result.getValues()) {
            Interpretation i = interpreter.of(v, result.getResultDate());
            if (i.technicalStatus() != null) {
                throw new ResponseStatusException(HttpStatus.CONFLICT, v.getParameter().getLabel() + " : "
                        + i.messages().get(0) + " Corrigez la valeur avant de valider.");
            }
        }
        result.setStatus(ReviewStatus.VALIDATED);
        result.setValidatedBy(username);
        result.setValidatedAt(LocalDateTime.now());
        result.setReviewNote(null);
        LabResult saved = results.save(result);
        alertOnCriticalValues(saved, interpreter);
        return toDto(saved, interpreter);
    }

    /** A pending result can be deleted (wrong file, wrong patient). A validated one cannot. */
    @Transactional
    public void delete(Long id) {
        LabResult result = find(id);
        requirePending(result);
        results.delete(result);
        storage.delete(result.getStoredFileName());
    }

    // ---------- history, graphs, comparison ----------

    @Transactional(readOnly = true)
    public EvolutionResponse evolution(Long patientId, String parameterCode, LocalDate from, LocalDate to) {
        AnalysisParameter parameter = parameters.findByCodeAndActiveTrue(parameterCode.toUpperCase())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Unknown parameter"));
        LocalDate start = from == null ? LocalDate.of(1900, 1, 1) : from;
        LocalDate end = to == null ? LocalDate.of(9999, 12, 31) : to;
        InterpretationService.Interpreter interpreter = interpretation.forPatient(patientId);
        List<EvolutionPoint> points = values.findValidatedSeries(patientId, parameter.getCode(), start, end).stream()
                .map(v -> point(v.getLabResult(), v, interpreter))
                .toList();
        return new EvolutionResponse(toDto(parameter, interpreter.supportedUnits(parameter)), points);
    }

    /** Compares validated results of the same patient, parameter by parameter, oldest to newest. */
    @Transactional(readOnly = true)
    public List<ComparisonRow> compare(List<Long> ids) {
        Set<Long> distinct = new LinkedHashSet<>(ids);
        if (distinct.size() < 2) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Select at least two results");
        }
        List<LabResult> selected = new ArrayList<>(results.findAllById(distinct));
        if (selected.size() != distinct.size()) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Result not found");
        }
        if (selected.stream().map(LabResult::getPatientId).distinct().count() > 1) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Results must belong to the same patient");
        }
        if (selected.stream().anyMatch(r -> r.getStatus() != ReviewStatus.VALIDATED)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Only validated results can be compared");
        }
        selected.sort(Comparator.comparing(LabResult::getResultDate).thenComparing(LabResult::getId));
        InterpretationService.Interpreter interpreter = interpretation.forPatient(selected.get(0).getPatientId());

        Map<Long, List<EvolutionPoint>> pointsByParameter = new LinkedHashMap<>();
        Map<Long, AnalysisParameter> parameterById = new LinkedHashMap<>();
        for (LabResult result : selected) {
            for (LabValue v : result.getValues()) {
                parameterById.putIfAbsent(v.getParameter().getId(), v.getParameter());
                pointsByParameter.computeIfAbsent(v.getParameter().getId(), k -> new ArrayList<>())
                        .add(point(result, v, interpreter));
            }
        }
        List<ComparisonRow> rows = new ArrayList<>();
        pointsByParameter.forEach((parameterId, points) -> {
            Double change = points.size() < 2 ? null
                    : points.get(points.size() - 1).value() - points.get(0).value();
            AnalysisParameter parameter = parameterById.get(parameterId);
            rows.add(new ComparisonRow(toDto(parameter, interpreter.supportedUnits(parameter)), points, change));
        });
        return rows;
    }

    /** After the commit, tells the notification service about every critical value (best effort, never blocks). */
    private void alertOnCriticalValues(LabResult saved, InterpretationService.Interpreter interpreter) {
        List<LabCriticalEvent> events = saved.getValues().stream()
                .map(v -> Map.entry(v, interpreter.of(v, saved.getResultDate())))
                .filter(e -> e.getValue().critical())
                .map(e -> new LabCriticalEvent(saved.getPatientId(), saved.getId(), e.getKey().getParameter().getLabel(),
                        e.getKey().getValue(), e.getKey().getParameter().getUnit(), e.getValue().flag().name()))
                .toList();
        if (events.isEmpty()) {
            return;
        }
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                events.forEach(notifications::labCritical);
            }
        });
    }

    // ---------- patient portal (official results of one patient only) ----------

    @Transactional(readOnly = true)
    public List<ResultDto> listValidatedFor(Long patientId) {
        InterpretationService.Interpreter interpreter = interpretation.forPatient(patientId);
        return results.findByPatientIdAndStatusOrderByResultDateDescIdDesc(patientId, ReviewStatus.VALIDATED).stream()
                .map(r -> toDto(r, interpreter)).toList();
    }

    /** 404 (not 403) when the result belongs to someone else or is not validated, so nothing leaks. */
    @Transactional(readOnly = true)
    public ResultDto getValidatedFor(Long id, Long patientId) {
        return toDto(findValidatedFor(id, patientId), interpretation.forPatient(patientId));
    }

    @Transactional(readOnly = true)
    public void requireValidatedFor(Long id, Long patientId) {
        findValidatedFor(id, patientId);
    }

    private LabResult findValidatedFor(Long id, Long patientId) {
        LabResult result = find(id);
        if (!result.getPatientId().equals(patientId) || result.getStatus() != ReviewStatus.VALIDATED) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Result not found");
        }
        return result;
    }

    // ---------- helpers ----------

    private LabResult find(Long id) {
        return results.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Result not found"));
    }

    private void requirePending(LabResult result) {
        if (result.getStatus() != ReviewStatus.PENDING_REVIEW) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "This result is already validated");
        }
    }

    private void checkNotInFuture(LocalDate date) {
        if (date.isAfter(LocalDate.now())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "The result date cannot be in the future");
        }
    }

    private LabResult newResult(Long patientId, Long consultationId, LocalDate resultDate,
                                EntryMode mode, String username) {
        LabResult result = new LabResult();
        result.setPatientId(patientId);
        result.setConsultationId(consultationId);
        result.setResultDate(resultDate);
        result.setEntryMode(mode);
        result.setStatus(ReviewStatus.PENDING_REVIEW);
        result.setUploadedBy(username);
        return result;
    }

    /**
     * Adds the values typed or corrected by a person; each parameter must exist in the catalogue and appear only once.
     * The unit written on the paper (optional) is converted to the catalogue unit, and the original value, unit and
     * laboratory interval are kept next to it. An unsupported unit and an impossible value are refused here (a person
     * typed them: it is a typing error), whereas values read from a file are kept and flagged so they can be fixed.
     *
     * @param previous values of the same result before a correction: their printed laboratory interval is kept when
     *                 the new input does not give one
     */
    private void applyValues(LabResult result, List<ValueInput> inputs, Map<Long, LabValue> previous) {
        Set<Long> ids = inputs.stream().map(ValueInput::parameterId).collect(Collectors.toSet());
        if (ids.size() != inputs.size()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "A parameter appears more than once");
        }
        Map<Long, AnalysisParameter> byId = parameters.findAllById(ids).stream()
                .filter(AnalysisParameter::isActive)
                .collect(Collectors.toMap(AnalysisParameter::getId, p -> p));
        if (byId.size() != ids.size()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Unknown parameter");
        }
        Map<Long, List<UnitDef>> defs = interpretation.unitDefs();
        for (ValueInput input : inputs) {
            AnalysisParameter parameter = byId.get(input.parameterId());
            List<UnitDef> parameterDefs = defs.getOrDefault(parameter.getId(), List.of());
            UnitDef def = Units.find(parameterDefs, parameter.getUnit(), input.unit());
            if (def == null) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, parameter.getLabel() + " : unité « "
                        + input.unit() + " » non prise en charge (unités acceptées : "
                        + String.join(", ", unitNames(parameter, defs)) + ")");
            }
            checkNumber(parameter, input.value());
            double canonical = Units.clean(def.toBase(input.value()));
            checkPlausible(parameter, canonical, input.value(), input.unit());

            Double refMin = input.labRefMin() == null ? null : Units.clean(def.toBase(input.labRefMin()));
            Double refMax = input.labRefMax() == null ? null : Units.clean(def.toBase(input.labRefMax()));
            if (refMin != null && refMax != null && refMin > refMax) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, parameter.getLabel()
                        + " : l'intervalle de référence du laboratoire est incohérent (minimum supérieur au maximum)");
            }
            String refText = input.labRefText();
            LabValue before = previous.get(parameter.getId());
            if (refMin == null && refMax == null && refText == null && before != null) {
                refMin = before.getLabRefMin();
                refMax = before.getLabRefMax();
                refText = before.getLabRefText();
            }
            LabValue value = new LabValue(result, parameter, canonical);
            boolean unitWritten = input.unit() != null && !input.unit().isBlank();
            value.setProvenance(input.value(), unitWritten ? def.unit() : null, refMin, refMax, refText, false, null);
            result.getValues().add(value);
        }
    }

    /**
     * A value read from a document, kept even when something is wrong with it (the assistant corrects it at review):
     * a supported unit is converted (exact factors), an unsupported one is kept as printed and shows as UNIT_MISMATCH.
     */
    private LabValue extractedValue(LabResult result, AnalysisParameter parameter, Extracted e, List<UnitDef> defs) {
        UnitDef def = Units.find(defs, parameter.getUnit(), e.unit());
        Double value = e.value();
        Double refMin = e.refMin();
        Double refMax = e.refMax();
        String enteredUnit = e.unit();
        if (def != null) {
            value = Units.clean(def.toBase(e.value()));
            refMin = refMin == null ? null : Units.clean(def.toBase(refMin));
            refMax = refMax == null ? null : Units.clean(def.toBase(refMax));
            enteredUnit = e.unit() == null ? null : def.unit();
        } else {
            // Unsupported unit: nothing is converted, and the interval (in that unknown unit) is not used
            refMin = null;
            refMax = null;
        }
        String notes = String.join("|", e.notes());
        LabValue labValue = new LabValue(result, parameter, value);
        labValue.setProvenance(e.value(), enteredUnit, refMin, refMax, e.refText(), true,
                notes.isEmpty() ? null : notes.substring(0, Math.min(notes.length(), 600)));
        return labValue;
    }

    private static void checkNumber(AnalysisParameter p, Double value) {
        if (value == null || value.isNaN() || value.isInfinite()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, p.getLabel() + " : valeur manquante ou invalide");
        }
    }

    /**
     * A value typed by a person must be a possible value of the parameter (a typing error such as 1000 g/L for a
     * glucose is refused). This is a technical limit, NOT a reference interval and NOT a target: a value outside the
     * healthy range, outside the target or even critical is accepted.
     */
    private static void checkPlausible(AnalysisParameter p, double canonical, double typed, String typedUnit) {
        boolean tooLow = p.getValidMin() != null && canonical < p.getValidMin();
        boolean tooHigh = p.getValidMax() != null && canonical > p.getValidMax();
        if (tooLow || tooHigh) {
            String shown = fmt(typed) + " " + (typedUnit == null || typedUnit.isBlank() ? p.getUnit() : typedUnit);
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    p.getLabel() + " : la valeur " + shown + " est impossible (plage plausible "
                            + fmt(p.getValidMin()) + " – " + fmt(p.getValidMax()) + " " + p.getUnit() + ")");
        }
    }

    private static String fmt(Double n) {
        if (n == null) {
            return "?";
        }
        return (n == Math.rint(n) ? String.valueOf(n.longValue()) : String.valueOf(n)).replace('.', ',');
    }

    private String cleanFileName(String original) {
        if (original == null || original.isBlank()) {
            return "result";
        }
        String name = original.replace('\\', '/');
        name = name.substring(name.lastIndexOf('/') + 1);
        return name.length() > 200 ? name.substring(0, 200) : name;
    }

    private static List<String> unitNames(AnalysisParameter p, Map<Long, List<UnitDef>> defs) {
        List<String> names = new ArrayList<>();
        names.add(p.getUnit());
        defs.getOrDefault(p.getId(), List.of()).forEach(d -> names.add(d.unit()));
        return names;
    }

    private static EvolutionPoint point(LabResult result, LabValue v, InterpretationService.Interpreter interpreter) {
        Interpretation i = interpreter.of(v, result.getResultDate());
        return new EvolutionPoint(result.getId(), result.getResultDate(), v.getValue(), i.flag(), i);
    }

    private static ParameterDto toDto(AnalysisParameter p, List<String> supportedUnits) {
        return new ParameterDto(p.getId(), p.getCode(), p.getLabel(), p.getUnit(), p.getRefMin(), p.getRefMax(),
                p.getValidMin(), p.getValidMax(), p.getCriticalLow(), p.getCriticalHigh(), p.getLimitsSource(),
                supportedUnits);
    }

    private static ResultDto toDto(LabResult r, InterpretationService.Interpreter interpreter) {
        List<ValueDto> valueDtos = r.getValues().stream().map(v -> {
            Interpretation i = interpreter.of(v, r.getResultDate());
            return new ValueDto(v.getId(), toDto(v.getParameter(), interpreter.supportedUnits(v.getParameter())),
                    v.getValue(), i.flag(), i, v.getEnteredValue(), v.getEnteredUnit(), v.getLabRefText(),
                    v.isExtracted());
        }).toList();
        PatientContext c = interpreter.context();
        PatientContextDto context = new PatientContextDto(c.ageAt(r.getResultDate()),
                c.sex() == null ? null : c.sex().name(), c.diabetesType(), c.pregnant(), c.available());
        return new ResultDto(r.getId(), r.getPatientId(), r.getConsultationId(), r.getResultDate(),
                r.getFileName(), r.getStoredFileName() != null, r.getEntryMode(), r.getStatus(),
                r.getReviewNote(), r.getUploadedBy(), r.getUploadedAt(), r.getValidatedBy(),
                r.getValidatedAt(), valueDtos, context);
    }
}
