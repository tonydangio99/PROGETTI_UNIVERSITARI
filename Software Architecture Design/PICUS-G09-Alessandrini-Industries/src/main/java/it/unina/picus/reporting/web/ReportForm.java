package it.unina.picus.reporting.web;

import it.unina.picus.reporting.application.ReportDetailView;
import it.unina.picus.reporting.domain.BeneficiaryCounts;
import it.unina.picus.reporting.domain.ContractType;
import it.unina.picus.reporting.domain.Effort;
import it.unina.picus.reporting.domain.Employment;
import it.unina.picus.reporting.domain.OperatorLevel;
import it.unina.picus.reporting.domain.OperatorType;
import it.unina.picus.reporting.domain.PersonalData;
import it.unina.picus.reporting.domain.ServiceNetwork;
import org.springframework.format.annotation.DateTimeFormat;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * All the fields of the quarterly report. Each section posts only its own fields (ADR-026);
 * the rules are checked by the domain, not by annotations here, so they exist in one place.
 */
public class ReportForm {

    // Section 1
    private String firstName;
    private String lastName;
    private String birthPlace;
    @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
    private LocalDate birthDate;
    private String fiscalCode;
    // Section 2
    private OperatorType operatorType;
    private ContractType contractType;
    private OperatorLevel level;
    // Section 3
    private BigDecimal hourlyCost;
    private Integer hours;
    // Section 4
    private Integer households;
    private Integer beneficiaries;
    private Integer women;
    private Integer men;
    private Integer under18;
    private Integer from18to29;
    private Integer from30to64;
    private Integer over64;
    private Integer withDisabilities;
    private Integer thirdCountryNationals;
    private Integer foreignersAndMinorities;
    private Integer homeless;
    // Section 5
    private Integer householdsToPublicServices;
    private Integer householdsToPrivateServices;
    // Computed by the server and only shown (ADR-025: "Totale ... da calcolare automaticamente")
    private Integer genderTotal;
    private Integer ageTotal;

    static ReportForm from(ReportDetailView r) {
        ReportForm f = new ReportForm();
        PersonalData p = r.personalData();
        f.firstName = p.firstName();
        f.lastName = p.lastName();
        f.birthPlace = p.birthPlace();
        f.birthDate = p.birthDate();
        f.fiscalCode = p.fiscalCode();
        Employment e = r.employment();
        f.operatorType = e.operatorType();
        f.contractType = e.contractType();
        f.level = e.level();
        f.hourlyCost = r.effort().hourlyCost();
        f.hours = r.effort().hours();
        BeneficiaryCounts b = r.beneficiaries();
        f.households = b.households();
        f.beneficiaries = b.beneficiaries();
        f.women = b.women();
        f.men = b.men();
        f.under18 = b.under18();
        f.from18to29 = b.from18to29();
        f.from30to64 = b.from30to64();
        f.over64 = b.over64();
        f.withDisabilities = b.withDisabilities();
        f.thirdCountryNationals = b.thirdCountryNationals();
        f.foreignersAndMinorities = b.foreignersAndMinorities();
        f.homeless = b.homeless();
        f.householdsToPublicServices = r.serviceNetwork().householdsToPublicServices();
        f.householdsToPrivateServices = r.serviceNetwork().householdsToPrivateServices();
        f.refreshTotals(r);
        return f;
    }

    void refreshTotals(ReportDetailView r) {
        genderTotal = r.beneficiaries().genderTotal();
        ageTotal = r.beneficiaries().ageTotal();
    }

    /**
     * Copies the saved values of every section except {@code currentSection} into this form.
     * Used after a POST with binding errors: the page now shows all sections stacked, but only
     * the posted section arrived from the browser, so the others are filled from the saved
     * report while the posted values (and their binding errors) stay untouched.
     */
    void copySavedSectionsFrom(ReportForm saved, int currentSection) {
        if (currentSection != 1) {
            firstName = saved.firstName;
            lastName = saved.lastName;
            birthPlace = saved.birthPlace;
            birthDate = saved.birthDate;
            fiscalCode = saved.fiscalCode;
        }
        if (currentSection != 2) {
            operatorType = saved.operatorType;
            contractType = saved.contractType;
            level = saved.level;
        }
        if (currentSection != 3) {
            hourlyCost = saved.hourlyCost;
            hours = saved.hours;
        }
        if (currentSection != 4) {
            households = saved.households;
            beneficiaries = saved.beneficiaries;
            women = saved.women;
            men = saved.men;
            under18 = saved.under18;
            from18to29 = saved.from18to29;
            from30to64 = saved.from30to64;
            over64 = saved.over64;
            withDisabilities = saved.withDisabilities;
            thirdCountryNationals = saved.thirdCountryNationals;
            foreignersAndMinorities = saved.foreignersAndMinorities;
            homeless = saved.homeless;
            genderTotal = saved.genderTotal;
            ageTotal = saved.ageTotal;
        }
        if (currentSection != 5) {
            householdsToPublicServices = saved.householdsToPublicServices;
            householdsToPrivateServices = saved.householdsToPrivateServices;
        }
    }

    PersonalData personalData() {
        return new PersonalData(firstName, lastName, birthPlace, birthDate, fiscalCode);
    }

    Employment employment() {
        return new Employment(operatorType, contractType, level);
    }

    Effort effort() {
        return new Effort(hourlyCost, hours);
    }

    BeneficiaryCounts beneficiaryCounts() {
        return new BeneficiaryCounts(households, beneficiaries, women, men, under18, from18to29, from30to64,
                over64, withDisabilities, thirdCountryNationals, foreignersAndMinorities, homeless);
    }

    ServiceNetwork serviceNetwork() {
        return new ServiceNetwork(householdsToPublicServices, householdsToPrivateServices);
    }

    public String getFirstName() { return firstName; }
    public void setFirstName(String firstName) { this.firstName = firstName; }
    public String getLastName() { return lastName; }
    public void setLastName(String lastName) { this.lastName = lastName; }
    public String getBirthPlace() { return birthPlace; }
    public void setBirthPlace(String birthPlace) { this.birthPlace = birthPlace; }
    public LocalDate getBirthDate() { return birthDate; }
    public void setBirthDate(LocalDate birthDate) { this.birthDate = birthDate; }
    public String getFiscalCode() { return fiscalCode; }
    public void setFiscalCode(String fiscalCode) { this.fiscalCode = fiscalCode; }
    public OperatorType getOperatorType() { return operatorType; }
    public void setOperatorType(OperatorType operatorType) { this.operatorType = operatorType; }
    public ContractType getContractType() { return contractType; }
    public void setContractType(ContractType contractType) { this.contractType = contractType; }
    public OperatorLevel getLevel() { return level; }
    public void setLevel(OperatorLevel level) { this.level = level; }
    public BigDecimal getHourlyCost() { return hourlyCost; }
    public void setHourlyCost(BigDecimal hourlyCost) { this.hourlyCost = hourlyCost; }
    public Integer getHours() { return hours; }
    public void setHours(Integer hours) { this.hours = hours; }
    public Integer getHouseholds() { return households; }
    public void setHouseholds(Integer households) { this.households = households; }
    public Integer getBeneficiaries() { return beneficiaries; }
    public void setBeneficiaries(Integer beneficiaries) { this.beneficiaries = beneficiaries; }
    public Integer getWomen() { return women; }
    public void setWomen(Integer women) { this.women = women; }
    public Integer getMen() { return men; }
    public void setMen(Integer men) { this.men = men; }
    public Integer getUnder18() { return under18; }
    public void setUnder18(Integer under18) { this.under18 = under18; }
    public Integer getFrom18to29() { return from18to29; }
    public void setFrom18to29(Integer from18to29) { this.from18to29 = from18to29; }
    public Integer getFrom30to64() { return from30to64; }
    public void setFrom30to64(Integer from30to64) { this.from30to64 = from30to64; }
    public Integer getOver64() { return over64; }
    public void setOver64(Integer over64) { this.over64 = over64; }
    public Integer getWithDisabilities() { return withDisabilities; }
    public void setWithDisabilities(Integer withDisabilities) { this.withDisabilities = withDisabilities; }
    public Integer getThirdCountryNationals() { return thirdCountryNationals; }
    public void setThirdCountryNationals(Integer thirdCountryNationals) { this.thirdCountryNationals = thirdCountryNationals; }
    public Integer getForeignersAndMinorities() { return foreignersAndMinorities; }
    public void setForeignersAndMinorities(Integer foreignersAndMinorities) { this.foreignersAndMinorities = foreignersAndMinorities; }
    public Integer getHomeless() { return homeless; }
    public void setHomeless(Integer homeless) { this.homeless = homeless; }
    public Integer getHouseholdsToPublicServices() { return householdsToPublicServices; }
    public void setHouseholdsToPublicServices(Integer v) { this.householdsToPublicServices = v; }
    public Integer getHouseholdsToPrivateServices() { return householdsToPrivateServices; }
    public void setHouseholdsToPrivateServices(Integer v) { this.householdsToPrivateServices = v; }
    public Integer getGenderTotal() { return genderTotal; }
    public Integer getAgeTotal() { return ageTotal; }
}
