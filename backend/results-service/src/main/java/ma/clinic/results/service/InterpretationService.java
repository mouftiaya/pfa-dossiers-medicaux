package ma.clinic.results.service;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import ma.clinic.results.client.PatientContextClient;
import ma.clinic.results.interpretation.IndividualTarget;
import ma.clinic.results.interpretation.Interpretation;
import ma.clinic.results.interpretation.InterpretationEngine;
import ma.clinic.results.interpretation.Measurement;
import ma.clinic.results.interpretation.ParameterLimits;
import ma.clinic.results.interpretation.PatientContext;
import ma.clinic.results.interpretation.ReferenceRule;
import ma.clinic.results.interpretation.Sex;
import ma.clinic.results.interpretation.TargetRule;
import ma.clinic.results.interpretation.Units;
import ma.clinic.results.interpretation.Units.UnitDef;
import ma.clinic.results.model.AnalysisParameter;
import ma.clinic.results.model.ClinicalTarget;
import ma.clinic.results.model.LabValue;
import ma.clinic.results.model.ParameterUnit;
import ma.clinic.results.model.PatientTarget;
import ma.clinic.results.model.ReferenceInterval;
import ma.clinic.results.repository.ClinicalTargetRepository;
import ma.clinic.results.repository.ParameterUnitRepository;
import ma.clinic.results.repository.PatientTargetRepository;
import ma.clinic.results.repository.ReferenceIntervalRepository;
import org.springframework.stereotype.Service;

/**
 * Loads what the interpretation needs (patient context, units, reference intervals, general and individual targets)
 * and hands it to the pure {@link InterpretationEngine}. One {@link Interpreter} per patient and request: the context
 * is fetched once, the rule tables (a few dozen rows) are read once.
 */
@Service
public class InterpretationService {

    private final ParameterUnitRepository units;
    private final ReferenceIntervalRepository references;
    private final ClinicalTargetRepository targets;
    private final PatientTargetRepository patientTargets;
    private final PatientContextClient contextClient;

    public InterpretationService(ParameterUnitRepository units, ReferenceIntervalRepository references,
                                 ClinicalTargetRepository targets, PatientTargetRepository patientTargets,
                                 PatientContextClient contextClient) {
        this.units = units;
        this.references = references;
        this.targets = targets;
        this.patientTargets = patientTargets;
        this.contextClient = contextClient;
    }

    /** Alternative units (with their exact conversion) by parameter id. */
    public Map<Long, List<UnitDef>> unitDefs() {
        Map<Long, List<UnitDef>> byParameter = new HashMap<>();
        for (ParameterUnit u : units.findAll()) {
            byParameter.computeIfAbsent(u.getParameter().getId(), k -> new ArrayList<>())
                    .add(new UnitDef(u.getUnit(), u.getFactorToBase(), u.getOffsetToBase()));
        }
        return byParameter;
    }

    /** For a patient whose file may be unreachable: the interpreter then applies no patient-dependent target. */
    public Interpreter forPatient(Long patientId) {
        return new Interpreter(contextClient.fetch(patientId), patientId);
    }

    /** The general rules applicable to a patient, for the "targets" screen. */
    public Interpreter forPatient(Long patientId, PatientContext context) {
        return new Interpreter(context, patientId);
    }

    public PatientContext contextOf(Long patientId) {
        return contextClient.fetch(patientId);
    }

    public final class Interpreter {

        private final PatientContext context;
        private final Map<Long, List<UnitDef>> unitDefs = unitDefs();
        private final Map<Long, List<ReferenceRule>> referenceRules = new HashMap<>();
        private final Map<Long, List<TargetRule>> targetRules = new HashMap<>();
        private final Map<Long, List<IndividualTarget>> individual = new HashMap<>();

        private Interpreter(PatientContext context, Long patientId) {
            this.context = context;
            for (ReferenceInterval r : references.findByActiveTrue()) {
                referenceRules.computeIfAbsent(r.getParameter().getId(), k -> new ArrayList<>()).add(toRule(r));
            }
            for (ClinicalTarget t : targets.findByActiveTrueOrderByIdAsc()) {
                targetRules.computeIfAbsent(t.getParameter().getId(), k -> new ArrayList<>()).add(toRule(t));
            }
            if (patientId != null) {
                for (PatientTarget t : patientTargets.findByPatientIdAndActiveTrue(patientId)) {
                    individual.computeIfAbsent(t.getParameter().getId(), k -> new ArrayList<>()).add(toIndividual(t));
                }
            }
        }

        public PatientContext context() {
            return context;
        }

        /** Catalogue unit first, then the accepted alternatives. */
        public List<String> supportedUnits(AnalysisParameter p) {
            List<String> names = new ArrayList<>();
            names.add(p.getUnit());
            unitDefs.getOrDefault(p.getId(), List.of()).forEach(d -> names.add(d.unit()));
            return names;
        }

        public List<ReferenceRule> referenceRulesOf(AnalysisParameter p) {
            return referenceRules.getOrDefault(p.getId(), List.of());
        }

        public List<TargetRule> targetRulesOf(AnalysisParameter p) {
            return targetRules.getOrDefault(p.getId(), List.of());
        }

        /** Interprets a stored value on the date of its result. */
        public Interpretation of(LabValue v, LocalDate date) {
            AnalysisParameter p = v.getParameter();
            List<UnitDef> defs = unitDefs.getOrDefault(p.getId(), List.of());
            boolean unitSupported = Units.find(defs, p.getUnit(), v.getEnteredUnit()) != null;
            Measurement m = new Measurement(v.getValue(), v.getEnteredValue(), v.getEnteredUnit(), unitSupported,
                    v.getLabRefMin(), v.getLabRefMax(), v.getLabRefText(), v.isExtracted(),
                    splitNotes(v.getExtractionNotes()));
            return InterpretationEngine.interpret(m, limitsOf(p), context, date,
                    referenceRulesOf(p), targetRulesOf(p), individual.getOrDefault(p.getId(), List.of()));
        }

        private ParameterLimits limitsOf(AnalysisParameter p) {
            return new ParameterLimits(p.getCode(), p.getLabel(), p.getUnit(), supportedUnits(p),
                    p.getValidMin(), p.getValidMax(), p.getCriticalLow(), p.getCriticalHigh(),
                    p.getRefMin(), p.getRefMax());
        }
    }

    // ---------- entity -> engine rule ----------

    static ReferenceRule toRule(ReferenceInterval r) {
        return new ReferenceRule(r.getId(), Sex.parse(r.getSex()), r.getAgeMin(), r.getAgeMax(), r.getPregnant(),
                r.getRefMin(), r.getRefMax(), r.getPopulation(), r.getSource(), r.getVersion(),
                r.isClinicianReviewed(), r.getEffectiveFrom(), r.getEffectiveTo());
    }

    static TargetRule toRule(ClinicalTarget t) {
        return new TargetRule(t.getId(), t.getDiabetesType(), t.getAgeMin(), t.getAgeMax(), Sex.parse(t.getSex()),
                t.getPregnant(), t.getTargetMin(), t.getTargetMax(), t.getCriticalLow(), t.getCriticalHigh(),
                t.getSource(), t.getVersion(), t.isClinicianReviewed(), t.getEffectiveFrom(), t.getEffectiveTo(),
                t.getNote());
    }

    static IndividualTarget toIndividual(PatientTarget t) {
        return new IndividualTarget(t.getId(), t.getTargetMin(), t.getTargetMax(), t.getCriticalLow(),
                t.getCriticalHigh(), t.getNote(), t.getSetBy(), t.getEffectiveFrom(), null);
    }

    static List<String> splitNotes(String notes) {
        if (notes == null || notes.isBlank()) {
            return List.of();
        }
        return Arrays.stream(notes.split("\\|")).map(String::trim).filter(s -> !s.isEmpty()).toList();
    }
}
