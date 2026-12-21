package it.unina.picus.catalog.web;

import it.unina.picus.catalog.application.CatalogService;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;

@Controller
@RequestMapping("/catalogo")
public class CatalogController {

    private final CatalogService catalogService;

    public CatalogController(CatalogService catalogService) {
        this.catalogService = catalogService;
    }

    @GetMapping
    public String viewCatalog(Model model) {
        model.addAttribute("measures", catalogService.findActiveMeasures());
        if (!model.containsAttribute("measureForm")) {
            model.addAttribute("measureForm", new MeasureForm());
        }
        return "catalog/list";
    }
}