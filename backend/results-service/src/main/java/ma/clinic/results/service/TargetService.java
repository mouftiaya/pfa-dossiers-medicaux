package ma.clinic.results.service;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

import ma.clinic.results.dto.ResultDtos.ParameterDto;
import ma.clinic.results.dto.ResultDtos.PatientContextDto;
import ma.clinic.results.dto.TargetDtos.ClinicalTargetDto;
import ma.clinic.results.dto.TargetDtos.GeneralTargetDto;
import ma.clinic.results.dto.TargetDtos.IndividualTargetDto;
import ma.clinic.results.dto.TargetDtos.IndividualTargetRequest;
import ma.clinic.results.dto.TargetDtos.ReferenceData;
import ma.clinic.results.dto.TargetDtos.ReferenceIntervalDto;
import ma.clinic.results.dto.TargetDtos.TargetOverview;
import ma.clinic.results.dto.TargetDtos.TargetRow;
import ma.clinic.results.interpretation.InterpretationEngine;
import ma.clinic.results.interpretation.PatientContext;
import ma.clinic.results.interpretation.RuleSelector;
import ma.clinic.results.interpretation.TargetRule;
import ma.clinic.results.model.AnalysisParameter;
import ma.clinic.results.model.PatientTarget;
import ma.clinic.results.repository.AnalysisParameterRepository;
import ma.clinic.results.repository.ClinicalTargetRepository;
import ma.clinic.results.repository.PatientTargetRepository;
import ma.clinic.results.repository.ReferenceIntervalRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

/**
 * Individual targets (set by the diabetologist, one patient and one parameter) and the read-only view of the
 * configured reference data. An individual target is never edited in place: a new version supersedes the old one.
 */
@Service
public class TargetService {

    private final AnalysisParameterRepository parameters;
    private final PatientTargetRepository patientTargets;
    private final ReferenceIntervalRepository references;
    private final ClinicalTargetRepository clinicalTargets;
    private final InterpretationService interpretation;

    public TargetService(AnalysisParameterRepository parameters, PatientTargetRepository patientTargets,
                         ReferenceIntervalRepository references, ClinicalTargetRepository clinicalTargets,
                         InterpretationService interpretation) {
        this.parameters = parameters;
        this.patientTargets = patientTargets;
        this.references = references;
        this.clinicalTargets = clinicalTargets;
        this.interpretation = interpretation;
    }

    /** For each parameter: the individual target, the general rule that would apply, and which one is in force today. */
    @Transactional(readOnly = true)
    public TargetOverview overview(Long patientId) {
        PatientContext context = interpretation.contextOf(patientId);
        InterpretationService.Interpreter interpreter = interpretation.forPatient(patientId, context);
        LocalDate today = LocalDate.now();
        List<TargetRow> rows = new ArrayList<>();
        for (AnalysisParameter p : parameters.findByActiveTrueOrderByLabel()) {
            PatientTarget individual = patientTargets.findByPatientIdAndParameterIdAndActiveTrue(patientId, p.getId())
                    .stream().findFirst().orElse(null);
            TargetRule rule = RuleSelector.selectTarget(interpreter.targetRulesOf(p), context, today);
            String effective = individual != null ? "INDIVIDUAL" : rule != null ? "GUIDELINE" : "NONE";
            String explanation = rule == null && individual == null
                    ? (interpreter.targetRulesOf(p).isEmpty()
                            ? "Pas de cible thérapeutique générale pour ce paramètre : comparaison à l'intervalle de référence."
                            : InterpretationEngine.explainMissingTarget(context, today))
                    : null;
            rows.add(new TargetRow(parameterDto(p, interpreter), effective,
                    individual == null ? null : toDto(individual),
                    rule == null ? null : new GeneralTargetDto(rule.min(), rule.max(), rule.source(), rule.version(),
                            rule.clinicianReviewed(), rule.note()),
                    explanation));
        }
        return new TargetOverview(new PatientContextDto(context.ageAt(today), context.sex() == null ? null : context.sex().name(),
                context.diabetesType(), context.pregnant(), context.available()), rows);
    }

    /** Doctor only (checked by the security configuration). */
    @Transactional
    public IndividualTargetDto set(Long patientId, String code, IndividualTargetRequest request, String username) {
        AnalysisParameter p = parameter(code);
        Double min = request.targetMin();
        Double max = request.targetMax();
        if (min == null && max == null) {
            throw bad("Indiquez au moins une limite (minimum et/ou maximum) pour l'objectif.");
        }
        if (min != null && max != null && min >= max) {
            throw bad("Le minimum de l'objectif doit être inférieur à son maximum.");
        }
        check(p, "minimum", min);
        check(p, "maximum", max);
        Double lowest = min != null ? min : max;
        Double highest = max != null ? max : min;
        if (request.criticalLow() != null && request.criticalLow() >= lowest) {
            throw bad("Le seuil critique bas doit être inférieur à l'objectif.");
        }
        if (request.criticalHigh() != null && request.criticalHigh() <= highest) {
            throw bad("Le seuil critique haut doit être supérieur à l'objectif.");
        }
        patientTargets.findByPatientIdAndParameterIdAndActiveTrue(patientId, p.getId())
                .forEach(PatientTarget::supersede);
        patientTargets.flush();
        PatientTarget saved = patientTargets.save(new PatientTarget(patientId, p, min, max, request.criticalLow(),
                request.criticalHigh(), request.note().trim(), username, request.effectiveFrom()));
        return toDto(saved);
    }

    /** Removes the individual target: the general rule (if any) applies again. The version stays as history. */
    @Transactional
    public void clear(Long patientId, String code) {
        AnalysisParameter p = parameter(code);
        List<PatientTarget> active = patientTargets.findByPatientIdAndParameterIdAndActiveTrue(patientId, p.getId());
        if (active.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Aucun objectif individuel pour ce paramètre");
        }
        active.forEach(PatientTarget::supersede);
    }

    /** All versions for one patient and one parameter, newest first. */
    @Transactional(readOnly = true)
    public List<IndividualTargetDto> history(Long patientId, String code) {
        AnalysisParameter p = parameter(code);
        return patientTargets.findByPatientIdAndParameterIdOrderByIdDesc(patientId, p.getId()).stream()
                .map(TargetService::toDto).toList();
    }

    /** Every configured reference interval and general target with its source and review status. */
    @Transactional(readOnly = true)
    public ReferenceData referenceData() {
        List<ReferenceIntervalDto> refs = references.findByActiveTrue().stream()
                .map(r -> new ReferenceIntervalDto(r.getParameter().getCode(), r.getParameter().getLabel(),
                        r.getParameter().getUnit(), r.getSex(), r.getAgeMin(), r.getAgeMax(), r.getPregnant(),
                        r.getRefMin(), r.getRefMax(), r.getPopulation(), r.getSource(), r.getVersion(),
                        r.isClinicianReviewed()))
                .toList();
        List<ClinicalTargetDto> tgs = clinicalTargets.findByActiveTrueOrderByIdAsc().stream()
                .map(t -> new ClinicalTargetDto(t.getParameter().getCode(), t.getParameter().getLabel(),
                        t.getParameter().getUnit(), t.getDiabetesType(), t.getAgeMin(), t.getAgeMax(), t.getSex(),
                        t.getPregnant(), t.getTargetMin(), t.getTargetMax(), t.getCriticalLow(), t.getCriticalHigh(),
                        t.getSource(), t.getVersion(), t.isClinicianReviewed(), t.getNote()))
                .toList();
        return new ReferenceData(refs, tgs);
    }

    // ---------- helpers ----------

    private AnalysisParameter parameter(String code) {
        return parameters.findByCodeAndActiveTrue(code.toUpperCase())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Paramètre inconnu"));
    }

    /** A bound of a target must itself be a possible value of the parameter. */
    private static void check(AnalysisParameter p, String what, Double v) {
        if (v == null) {
            return;
        }
        if ((p.getValidMin() != null && v < p.getValidMin()) || (p.getValidMax() != null && v > p.getValidMax())) {
            throw bad(p.getLabel() + " : le " + what + " " + v + " " + p.getUnit() + " est impossible (plage plausible "
                    + p.getValidMin() + " – " + p.getValidMax() + " " + p.getUnit() + ").");
        }
    }

    private static ResponseStatusException bad(String message) {
        return new ResponseStatusException(HttpStatus.BAD_REQUEST, message);
    }

    private static IndividualTargetDto toDto(PatientTarget t) {
        return new IndividualTargetDto(t.getId(), t.getTargetMin(), t.getTargetMax(), t.getCriticalLow(),
                t.getCriticalHigh(), t.getNote(), t.getSetBy(), t.getSetAt(), t.getEffectiveFrom());
    }

    private static ParameterDto parameterDto(AnalysisParameter p, InterpretationService.Interpreter interpreter) {
        return new ParameterDto(p.getId(), p.getCode(), p.getLabel(), p.getUnit(), p.getRefMin(), p.getRefMax(),
                p.getValidMin(), p.getValidMax(), p.getCriticalLow(), p.getCriticalHigh(), p.getLimitsSource(),
                interpreter.supportedUnits(p));
    }
}
