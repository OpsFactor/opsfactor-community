package com.opsfactor.community.web.restcontroller.planning;

import com.opsfactor.community.capability.supplyplanning.supplyplan.fileimport.SupplyPlanFileImportService;
import com.opsfactor.community.capability.configuration.facade.InterfaceLocaleService;
import com.opsfactor.community.capability.supplyplanning.supplyplan.fileimport.SupplyPlanFileImportService.PlanFiles;
import com.opsfactor.community.capability.supplyplanning.supplyplan.fileimport.SupplyPlanFileImportService.PlanMetadata;
import com.opsfactor.community.capability.supplyplanning.supplyplan.fileimport.SupplyPlanFileImportService.Result;
import com.opsfactor.community.platform.security.login.AuthenticationService;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ContentDisposition;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.annotation.Secured;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.multipart.MultipartHttpServletRequest;

import java.util.Locale;

import static org.springframework.http.HttpStatus.BAD_REQUEST;

/** Immediate import and workbook templates for the Process Execution page. */
@RestController
@ConditionalOnClass(name = "com.opsfactor.enterprise.capability.supplyplanning.distributionplan.integration.EnterpriseSupplyPlanFreightFileImport")
@RequiredArgsConstructor
public class SupplyPlanFileImportController {

    private static final String PATH = "/api/secured/planning/supply/import-from-files";
    private static final MediaType XLSX = MediaType.parseMediaType(
            "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet");

    private final SupplyPlanFileImportService importService;
    private final AuthenticationService authentication;
    private final InterfaceLocaleService interfaceLocaleService;

    /** Publishes the plan only after all supplied output families are committed. */
    @PostMapping(value = PATH, consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @Secured({"ROLE_ADMIN", "ROLE_SUPPLY_PLANNING_EXECUTION"})
    public ResponseEntity<Result> importPlan(
            @RequestParam("description") String description,
            @RequestParam("referencePeriod") String referencePeriod,
            @RequestParam("supplyNetworkVersionId") String supplyNetworkVersionId,
            @RequestParam("executionProfileId") String executionProfileId,
            @RequestParam(value = "demandPlanId", required = false) Long demandPlanId,
            @RequestParam(value = "productionFile", required = false) MultipartFile productionFile,
            @RequestParam(value = "distributionFile", required = false) MultipartFile distributionFile,
            @RequestParam(value = "freightFile", required = false) MultipartFile freightFile,
            @RequestParam(value = "fulfilledDemandFile", required = false) MultipartFile fulfilledDemandFile,
            @RequestParam(value = "inventoryFile", required = false) MultipartFile inventoryFile,
            HttpServletRequest request) {

        if (request != null && (request.getParameterMap().containsKey("timeBucket")
                || request instanceof MultipartHttpServletRequest multipart && multipart.getFileMap().containsKey("timeBucket"))) {
            throw new IllegalArgumentException("timeBucket is not accepted; the execution profile supplies the calendar.");
        }
        var metadata = new PlanMetadata(description, referencePeriod, supplyNetworkVersionId,
                executionProfileId, demandPlanId);
        var files = new PlanFiles(productionFile, distributionFile, freightFile, fulfilledDemandFile, inventoryFile);
        String user = authentication.getAuthenticatedUserId();
        Locale locale = Locale.forLanguageTag(interfaceLocaleService.getPreference(user).effectiveLocale());
        return ResponseEntity.ok(importService.importPlan(metadata, files, user, locale));

    }

    /** Downloads a workbook whose headings exactly match the import parser. */
    @GetMapping(PATH + "/template")
    @Secured({"ROLE_ADMIN", "ROLE_SUPPLY_PLANNING_EXECUTION"})
    public ResponseEntity<byte[]> template(@RequestParam("type") String type,
                                           @RequestParam(value = "localizedHeaders", defaultValue = "true") boolean localizedHeaders) {

        Locale locale = localizedHeaders
                ? Locale.forLanguageTag(interfaceLocaleService.getPreference(authentication.getAuthenticatedUserId()).effectiveLocale())
                : Locale.ENGLISH;
        byte[] content = importService.template(type, locale);
        return ResponseEntity.ok().contentType(XLSX)
                .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.attachment()
                        .filename("supply-plan-" + type + ".xlsx").build().toString())
                .body(content);

    }

    /** Validation messages retain the workbook and line that caused transaction failure. */
    @ExceptionHandler(IllegalArgumentException.class)
    public ProblemDetail badWorkbook(IllegalArgumentException exception) {

        return ProblemDetail.forStatusAndDetail(BAD_REQUEST, exception.getMessage());

    }

}
