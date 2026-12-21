package it.unina.picus.organizations.web;

import it.unina.picus.organizations.application.ErogatoriFilter;
import it.unina.picus.organizations.application.OrganizationService;
import it.unina.picus.organizations.application.RecipientCalendarView;
import it.unina.picus.organizations.application.RecipientView;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseBody;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.UUID;

@Controller
@RequestMapping("/banco/erogatori")
@PreAuthorize("hasRole('BANCO')")
public class ErogatoriController {

    private final OrganizationService organizationService;

    public ErogatoriController(OrganizationService organizationService) {
        this.organizationService = organizationService;
    }

    @GetMapping
    public String listErogatori(@RequestParam(required = false) UUID measureId,
                                @RequestParam(required = false) String q,
                                @RequestParam(required = false) String availability,
                                @RequestParam(required = false, defaultValue = "false") boolean onlyAvailable,
                                @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date,
                                @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.TIME) LocalTime startTime,
                                @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.TIME) LocalTime endTime,
                                @RequestParam(required = false) String municipalityCode,
                                @RequestParam(required = false) Double radiusKm,
                                Model model) {
        Boolean requiredAvailable = resolveAvailabilityFilter(availability, onlyAvailable);
        String selectedAvailability = resolveSelectedOption(availability, onlyAvailable);
        String normalizedMunicipalityCode = (municipalityCode != null && !municipalityCode.isBlank())
                ? municipalityCode.trim()
                : null;

        ErogatoriFilter filter = new ErogatoriFilter(
                measureId,
                q,
                date,
                startTime,
                endTime,
                requiredAvailable,
                normalizedMunicipalityCode,
                radiusKm
        );

        try {
            List<RecipientView> erogatori = organizationService.search(filter);
            model.addAttribute("erogatori", erogatori);
        } catch (IllegalArgumentException ex) {
            model.addAttribute("errorMessage", ex.getMessage());
            model.addAttribute("erogatori", List.of());
        }

        model.addAttribute("measures", organizationService.selectableMeasures());
        model.addAttribute("municipalities", organizationService.selectableMunicipalities());
        model.addAttribute("measureId", measureId);
        model.addAttribute("q", q);
        model.addAttribute("availability", selectedAvailability);
        model.addAttribute("date", date);
        model.addAttribute("startTime", startTime);
        model.addAttribute("endTime", endTime);
        model.addAttribute("municipalityCode", normalizedMunicipalityCode);
        model.addAttribute("radiusKm", radiusKm);
        return "organizations/erogatori";
    }

    @GetMapping("/{recipientId}/calendario")
    @ResponseBody
    public RecipientCalendarView getRecipientCalendar(@PathVariable UUID recipientId,
                                                      @RequestParam(required = false) Integer year,
                                                      @RequestParam(required = false) Integer month) {
        return organizationService.getRecipientCalendarMonth(recipientId, year, month);
    }

    private Boolean resolveAvailabilityFilter(String availability, boolean onlyAvailable) {
        if ("AVAILABLE".equalsIgnoreCase(availability) || onlyAvailable) {
            return Boolean.TRUE;
        }
        if ("UNAVAILABLE".equalsIgnoreCase(availability)) {
            return Boolean.FALSE;
        }
        return null;
    }

    private String resolveSelectedOption(String availability, boolean onlyAvailable) {
        if ("AVAILABLE".equalsIgnoreCase(availability) || onlyAvailable) {
            return "AVAILABLE";
        }
        if ("UNAVAILABLE".equalsIgnoreCase(availability)) {
            return "UNAVAILABLE";
        }
        return "";
    }
}
