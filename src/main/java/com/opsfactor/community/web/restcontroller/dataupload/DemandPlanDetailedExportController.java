package com.opsfactor.community.web.restcontroller.dataupload;

import com.opsfactor.community.capability.demandplanning.export.DemandPlanDetailedExportService;
import com.opsfactor.community.capability.configuration.facade.InterfaceLocaleService;
import com.opsfactor.community.platform.security.login.AuthenticationService;
import io.swagger.v3.oas.annotations.tags.Tag;
import io.swagger.v3.oas.annotations.tags.Tags;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.access.annotation.Secured;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import java.time.LocalDate;
import java.util.List;
import java.util.Locale;

/** Superficie compartilhada somente leitura para o arquivo detalhado de Demand Plan. */
@Tags({
        @Tag(name = "Demand Planning"),
        @Tag(name = "Data Upload")
})
@RestController
public class DemandPlanDetailedExportController {

    /** Service que monta a fotografia detalhada do Demand Plan para download. */
    @Autowired
    private DemandPlanDetailedExportService demandPlanDetailedExportService;
    @Autowired
    private InterfaceLocaleService interfaceLocaleService;
    @Autowired
    private AuthenticationService authenticationService;

    /** Baixa a fotografia detalhada integral do Demand Plan solicitado. */
    @GetMapping("api/secured/data/file/demandplan/{demandPlanId}")
    @Secured("ROLE_ADMIN")
    public List<List<Object>> getDemandPlanDetailedFile(
            @PathVariable("demandPlanId") Long demandPlanId) {

        return localizeRequestedFile(demandPlanDetailedExportService.getFile(demandPlanId));

    }

    /** Baixa somente o bucket operacional que contem a data solicitada. */
    @GetMapping("api/secured/data/file/demandplan/{demandPlanId}/period/{referenceDate}")
    @Secured("ROLE_ADMIN")
    public List<List<Object>> getDemandPlanDetailedPeriodFile(
            @PathVariable("demandPlanId") Long demandPlanId,
            @PathVariable("referenceDate") @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate referenceDate) {

        return localizeRequestedFile(demandPlanDetailedExportService.getFileByPeriod(demandPlanId, referenceDate));

    }

    /** Só altera títulos de CSV/XLSX; JSON e formatos estruturados seguem canônicos. */
    private List<List<Object>> localizeRequestedFile(List<List<Object>> rows) {

        if (!(RequestContextHolder.getRequestAttributes() instanceof ServletRequestAttributes attributes)) return rows;
        var request = attributes.getRequest();
        String format = request.getParameter("format");
        format = format == null ? "" : format.trim();
        if ((!"csv".equalsIgnoreCase(format) && !"xlsx".equalsIgnoreCase(format))
                || "false".equalsIgnoreCase(request.getParameter("localizedHeaders"))) return rows;
        Locale locale = Locale.forLanguageTag(interfaceLocaleService
                .getPreference(authenticationService.getAuthenticatedUserId()).effectiveLocale());
        return DemandPlanDetailedExportService.localizeFileHeaders(rows, locale);

    }
}
