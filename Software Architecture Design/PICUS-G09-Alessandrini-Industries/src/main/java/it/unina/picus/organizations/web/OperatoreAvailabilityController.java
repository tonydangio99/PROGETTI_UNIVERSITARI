package it.unina.picus.organizations.web;

import it.unina.picus.catalog.api.MeasureDto;
import it.unina.picus.organizations.application.OrganizationService;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.time.DayOfWeek;
import java.util.List;
import java.util.UUID;

@Controller
@RequestMapping("/calendario")
@PreAuthorize("hasAnyRole('OPT', 'OPERATORE')")
public class OperatoreAvailabilityController {

    private final OrganizationService organizationService;

    public OperatoreAvailabilityController(OrganizationService organizationService) {
        this.organizationService = organizationService;
    }

    @GetMapping
    public String showCalendar(Model model) {
        List<MeasureDto> offeredMeasures = organizationService.getCurrentOperatorOfferedMeasures();
        if (!model.containsAttribute("availabilityForm")) {
            AvailabilityForm form = new AvailabilityForm();
            if (offeredMeasures.size() == 1) {
                form.setMeasureId(offeredMeasures.get(0).id());
            }
            model.addAttribute("availabilityForm", form);
        }
        populatePageModel(model, offeredMeasures);
        return "organizations/calendario";
    }

    @PostMapping
    public String saveAvailability(@ModelAttribute("availabilityForm") AvailabilityForm form,
                                   Model model,
                                   RedirectAttributes redirectAttributes) {
        try {
            organizationService.registerCurrentOperatorAvailability(
                    form.getMeasureId(),
                    form.getDate(),
                    form.getDaysOfWeek(),
                    form.getRangeStart(),
                    form.getRangeEnd(),
                    form.getStartTime(),
                    form.getEndTime(),
                    form.getSlotDurationMinutes()
            );
            redirectAttributes.addFlashAttribute("successMessage", "Disponibilità aggiornata correttamente");
            return "redirect:/calendario";
        } catch (IllegalArgumentException | IllegalStateException ex) {
            model.addAttribute("errorMessage", ex.getMessage());
            populatePageModel(model, organizationService.getCurrentOperatorOfferedMeasures());
            return "organizations/calendario";
        }
    }

    @PostMapping("/{slotId}/delete")
    public String deleteAvailability(@PathVariable UUID slotId,
                                     RedirectAttributes redirectAttributes) {
        try {
            organizationService.removeCurrentOperatorAvailability(slotId);
            redirectAttributes.addFlashAttribute("successMessage", "Disponibilità aggiornata correttamente");
        } catch (IllegalArgumentException | IllegalStateException ex) {
            redirectAttributes.addFlashAttribute("errorMessage", ex.getMessage());
        }
        return "redirect:/calendario";
    }

    private void populatePageModel(Model model, List<MeasureDto> offeredMeasures) {
        model.addAttribute("offeredMeasures", offeredMeasures);
        model.addAttribute("availabilities", organizationService.getCurrentOperatorAvailabilities());
        model.addAttribute("weekDays", DayOfWeek.values());
    }
}