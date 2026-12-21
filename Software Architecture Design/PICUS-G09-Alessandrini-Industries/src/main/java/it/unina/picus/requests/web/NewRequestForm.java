package it.unina.picus.requests.web;

import it.unina.picus.requests.domain.BeneficiaryType;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.UUID;

/**
 * Form di invio richiesta per US#11 (ADR-016): raccoglie misura, tipo/dimensione beneficiario
 * ed eventuali dettagli facoltativi di supporto (senza dati identificativi dell'assistito).
 */
public class NewRequestForm {

    @NotNull(message = "Selezionare una misura")
    private UUID measureId;

    @NotNull(message = "Selezionare il tipo di beneficiario")
    private BeneficiaryType beneficiaryType;

    @Min(value = 1, message = "Il numero di componenti del nucleo deve essere almeno 1")
    private Integer householdSize;

    @Size(max = 1000, message = "I dettagli non possono superare i 1000 caratteri")
    private String details;

    public UUID getMeasureId() { return measureId; }
    public void setMeasureId(UUID measureId) { this.measureId = measureId; }

    public BeneficiaryType getBeneficiaryType() { return beneficiaryType; }
    public void setBeneficiaryType(BeneficiaryType beneficiaryType) { this.beneficiaryType = beneficiaryType; }

    public Integer getHouseholdSize() { return householdSize; }
    public void setHouseholdSize(Integer householdSize) { this.householdSize = householdSize; }

    public String getDetails() { return details; }
    public void setDetails(String details) { this.details = details; }
}
