package ma.clinic.results.config;

import ma.clinic.results.model.AnalysisParameter;
import ma.clinic.results.model.ClinicalTarget;
import ma.clinic.results.model.ParameterUnit;
import ma.clinic.results.model.ReferenceInterval;
import ma.clinic.results.interpretation.TargetRule;
import ma.clinic.results.repository.AnalysisParameterRepository;
import ma.clinic.results.repository.ClinicalTargetRepository;
import ma.clinic.results.repository.ParameterUnitRepository;
import ma.clinic.results.repository.ReferenceIntervalRepository;
import org.springframework.boot.CommandLineRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Makes sure the reference data is complete at every start. Everything is additive and idempotent: a missing row is
 * created, a row that exists is never overwritten (the doctor's changes and the history are kept).
 *
 * Four separate kinds of data (a value outside a healthy reference interval is NOT an error):
 *  1. the catalogue (AnalysisParameter): name, unit, technical limits (impossible values), default critical limits;
 *  2. biological reference intervals by population (ReferenceInterval): sex / age, with source and version;
 *  3. general therapeutic targets (ClinicalTarget): ONLY where a published guideline gives one (glycemia, HbA1c);
 *     no target is invented for creatinine, lipids, electrolytes, cardiac markers... they use the reference interval;
 *  4. individual targets (PatientTarget), set by the diabetologist per patient: not seeded.
 *
 * Every seeded row has clinicianReviewed = false: the numbers come from the sources written next to them but MUST be
 * confirmed by the doctor of the cabinet (and by the laboratory's own intervals, which the document's printed interval
 * overrides anyway) before any real use.
 */
@Configuration
public class DataInitializer {

    static final String ADULT = "Adulte (≥ 18 ans)";
    static final String CATALOGUE_V1 = "Valeurs usuelles adulte du catalogue de la première version du projet";
    static final String LIMITS_SOURCE = "Limites techniques et seuils critiques usuels du projet (non confirmés par le médecin du cabinet)";

    static final String ADA_GLYCEMIA_ADULT = "ADA Standards of Care in Diabetes, objectifs glycémiques : glycémie pré-prandiale 80–130 mg/dL (0,80–1,30 g/L), adultes non enceintes";
    static final String ADA_GLYCEMIA_PREGNANCY = "ADA Standards of Care in Diabetes 2026, grossesse : glycémie à jeun < 95 mg/dL (0,95 g/L)";
    static final String ADA_HBA1C_ADULT = "ADA Standards of Care in Diabetes 2026, objectifs glycémiques : HbA1c < 7 % pour de nombreux adultes non enceintes";
    static final String ADA_HBA1C_PREGNANCY = "ADA Standards of Care in Diabetes 2026, grossesse : HbA1c < 6 % si atteignable sans hypoglycémie significative";
    static final String MAYO_CREATININE = "Mayo Clinic, test de la créatinine (valeurs typiques, sérum) : hommes 0,74–1,35 mg/dL, femmes 0,59–1,04 mg/dL";

    @Bean
    CommandLineRunner seedParameters(AnalysisParameterRepository parameters, ParameterUnitRepository units,
                                     ReferenceIntervalRepository references, ClinicalTargetRepository targets) {
        return args -> {
            // code, label, unit, refMin, refMax, aliases (to find the value in the text), validMin, validMax, criticalLow, criticalHigh
            AnalysisParameter glycemia = ensure(parameters, new AnalysisParameter("GLYCEMIA", "Glycémie à jeun", "g/L", 0.70, 1.10,
                    "glycemie a jeun;glycemie veineuse;glycemie;glucose", 0.10, 10.0, 0.50, 3.00));
            AnalysisParameter hba1c = ensure(parameters, new AnalysisParameter("HBA1C", "HbA1c", "%", 4.0, 5.6,
                    "hba1c;hb a1c;hemoglobine glyquee;hemoglobine a1c", 2.0, 20.0, null, 14.0));
            AnalysisParameter chol = ensure(parameters, new AnalysisParameter("CHOL_TOTAL", "Cholestérol total", "g/L", null, 2.00,
                    "cholesterol total;cholesterolemie totale;cholesterolemie", 0.30, 10.0, null, null));
            AnalysisParameter ldl = ensure(parameters, new AnalysisParameter("LDL", "LDL-cholestérol", "g/L", null, 1.60,
                    "ldl cholesterol;cholesterol ldl;ldl-c;ldl", 0.05, 8.0, null, null));
            AnalysisParameter tg = ensure(parameters, new AnalysisParameter("TRIGLYCERIDES", "Triglycérides", "g/L", null, 1.50,
                    "triglycerides;triglyceridemie", 0.10, 30.0, null, 5.0));
            AnalysisParameter creatinine = ensure(parameters, new AnalysisParameter("CREATININE", "Créatinine", "mg/L", 6.0, 13.0,
                    "creatinine;creatininemie", 1.0, 150.0, null, 50.0));
            // Cardiology
            AnalysisParameter hdl = ensure(parameters, new AnalysisParameter("HDL", "HDL-cholestérol", "g/L", 0.40, null,
                    "hdl cholesterol;cholesterol hdl;hdl-c;hdl", 0.05, 3.0, null, null));
            AnalysisParameter potassium = ensure(parameters, new AnalysisParameter("POTASSIUM", "Potassium", "mmol/L", 3.5, 5.0,
                    "potassium;kaliemie;potassemie", 1.5, 10.0, 2.5, 6.5));
            AnalysisParameter sodium = ensure(parameters, new AnalysisParameter("SODIUM", "Sodium", "mmol/L", 135.0, 145.0,
                    "sodium;natremie", 100.0, 180.0, 120.0, 160.0));
            AnalysisParameter urea = ensure(parameters, new AnalysisParameter("UREA", "Urée", "g/L", 0.15, 0.45,
                    "uree;uremie;urea", 0.02, 5.0, null, null));
            AnalysisParameter troponin = ensure(parameters, new AnalysisParameter("TROPONIN", "Troponine", "ng/L", null, 14.0,
                    "troponine us;troponine;troponin;hs troponin", 0.0, 100000.0, null, 100.0));
            AnalysisParameter ntProBnp = ensure(parameters, new AnalysisParameter("NT_PROBNP", "NT-proBNP", "pg/mL", null, 125.0,
                    "nt-probnp;nt probnp;nt pro bnp;probnp", 0.0, 70000.0, null, 5000.0));

            // ---- supported units: canonical = entered * factor + offset (molar masses, NGSP/IFCC equation) ----
            unit(units, glycemia, "mg/dL", 0.01, 0);
            unit(units, glycemia, "mmol/L", 0.18016, 0);       // glucose, 180.16 g/mol
            unit(units, hba1c, "mmol/mol", 0.09148, 2.152);    // NGSP % = 0.09148 * IFCC + 2.152
            unit(units, chol, "mg/dL", 0.01, 0);
            unit(units, chol, "mmol/L", 0.3867, 0);            // cholesterol, 386.65 g/mol
            unit(units, ldl, "mg/dL", 0.01, 0);
            unit(units, ldl, "mmol/L", 0.3867, 0);
            unit(units, hdl, "mg/dL", 0.01, 0);
            unit(units, hdl, "mmol/L", 0.3867, 0);
            unit(units, tg, "mg/dL", 0.01, 0);
            unit(units, tg, "mmol/L", 0.8857, 0);              // triglycerides, about 885.4 g/mol
            unit(units, creatinine, "mg/dL", 10, 0);
            unit(units, creatinine, "µmol/L", 0.11312, 0);     // creatinine, 113.12 g/mol
            unit(units, urea, "mg/dL", 0.01, 0);
            unit(units, urea, "mmol/L", 0.06006, 0);           // urea, 60.06 g/mol
            unit(units, potassium, "mEq/L", 1, 0);
            unit(units, sodium, "mEq/L", 1, 0);
            unit(units, troponin, "pg/mL", 1, 0);              // 1 ng/L = 1 pg/mL
            unit(units, troponin, "ng/mL", 1000, 0);
            unit(units, ntProBnp, "ng/L", 1, 0);               // 1 ng/L = 1 pg/mL

            // ---- biological reference intervals (healthy reference population), by population ----
            for (AnalysisParameter p : new AnalysisParameter[] {glycemia, hba1c, chol, ldl, tg, creatinine, hdl,
                    potassium, sodium, urea, troponin, ntProBnp}) {
                reference(references, p, null, 18, null, p.getRefMin(), p.getRefMax(), ADULT, CATALOGUE_V1, "catalogue-v1");
            }
            reference(references, creatinine, "M", 18, null, 7.4, 13.5, "Homme adulte", MAYO_CREATININE, "Mayo Clinic, consulté en 2026");
            reference(references, creatinine, "F", 18, null, 5.9, 10.4, "Femme adulte", MAYO_CREATININE, "Mayo Clinic, consulté en 2026");

            // ---- general therapeutic targets: only where a published guideline gives one ----
            target(targets, glycemia, 18, null, false, 0.80, 1.30, ADA_GLYCEMIA_ADULT, "ADA, « Glycemic targets » (éd. 2023)",
                    "Cible ADA de la glycémie capillaire pré-prandiale, appliquée ici à la glycémie à jeun du laboratoire : à valider par le diabétologue.");
            target(targets, glycemia, null, null, true, null, 0.95, ADA_GLYCEMIA_PREGNANCY, "ADA 2026",
                    "Grossesse (diabète pré-existant ou gestationnel).");
            target(targets, hba1c, 18, 64, false, null, 7.0, ADA_HBA1C_ADULT, "ADA 2026",
                    "Objectif général, à individualiser (hypoglycémies, comorbidités). Non appliqué dès 65 ans : l'objectif dépend de l'état de santé, le diabétologue le définit.");
            target(targets, hba1c, null, null, true, null, 6.0, ADA_HBA1C_PREGNANCY, "ADA 2026",
                    "Grossesse : < 6 % si atteignable sans hypoglycémie significative.");
            // No general target for children and adolescents, older adults, lipids, creatinine, electrolytes, cardiac markers:
            // they are either individualised by the diabetologist (PatientTarget) or compared with the reference interval only.
        };
    }

    private AnalysisParameter ensure(AnalysisParameterRepository parameters, AnalysisParameter wanted) {
        AnalysisParameter existing = parameters.findByCode(wanted.getCode()).orElse(null);
        if (existing == null) {
            wanted.setLimitsSource(LIMITS_SOURCE);
            return parameters.save(wanted);
        }
        boolean changed = false;
        if (existing.getValidMin() == null && existing.getValidMax() == null
                && existing.getCriticalLow() == null && existing.getCriticalHigh() == null) {
            existing.setLimits(wanted.getValidMin(), wanted.getValidMax(),
                    wanted.getCriticalLow(), wanted.getCriticalHigh());
            changed = true;
        }
        if (existing.getLimitsSource() == null) {
            existing.setLimitsSource(LIMITS_SOURCE);
            changed = true;
        }
        return changed ? parameters.save(existing) : existing;
    }

    private void unit(ParameterUnitRepository units, AnalysisParameter p, String unit, double factor, double offset) {
        if (!units.existsByParameterIdAndUnit(p.getId(), unit)) {
            units.save(new ParameterUnit(p, unit, factor, offset));
        }
    }

    private void reference(ReferenceIntervalRepository references, AnalysisParameter p, String sex, Integer ageMin,
                           Integer ageMax, Double min, Double max, String population, String source, String version) {
        if ((min != null || max != null) && !references.existsByParameterIdAndPopulation(p.getId(), population)) {
            references.save(new ReferenceInterval(p, sex, ageMin, ageMax, null, min, max, population, source, version));
        }
    }

    private void target(ClinicalTargetRepository targets, AnalysisParameter p, Integer ageMin, Integer ageMax,
                        Boolean pregnant, Double min, Double max, String source, String version, String note) {
        if (!targets.existsByParameterIdAndSourceAndNote(p.getId(), source, note)) {
            targets.save(new ClinicalTarget(p, TargetRule.ANY_DIABETES, ageMin, ageMax, null, pregnant, min, max,
                    source, version, note));
        }
    }
}
