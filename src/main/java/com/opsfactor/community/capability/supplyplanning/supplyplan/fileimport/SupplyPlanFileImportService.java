package com.opsfactor.community.capability.supplyplanning.supplyplan.fileimport;

import com.opsfactor.community.platform.scheduler.services.TaskExecutionTime;
import com.opsfactor.community.capability.configuration.service.ParametrosGlobaisService;
import com.opsfactor.community.capability.demandplanning.demandplan.repository.DemandPlanRepository;
import com.opsfactor.community.capability.masterdata.measurement.unitofmeasure.domain.UnidadeMedida;
import com.opsfactor.community.capability.masterdata.measurement.unitofmeasure.repository.UnidadeMedidaRepository;
import com.opsfactor.community.capability.masterdata.network.location.domain.Location;
import com.opsfactor.community.capability.masterdata.network.location.repository.LocationRepository;
import com.opsfactor.community.capability.masterdata.network.supplynetwork.repository.VersaoMalhaRepository;
import com.opsfactor.community.capability.masterdata.product.material.domain.Produto;
import com.opsfactor.community.capability.masterdata.product.material.repository.ProdutoRepository;
import com.opsfactor.community.capability.masterdata.production.productionversion.domain.VersaoProducao;
import com.opsfactor.community.capability.masterdata.production.productionversion.repository.VersaoProducaoRepository;
import com.opsfactor.community.capability.supplyplanning.configuration.repository.PerfilExecucaoSupplyPlanRepository;
import com.opsfactor.community.capability.supplyplanning.distributionplan.domain.DistributionPlanItem;
import com.opsfactor.community.capability.supplyplanning.distributionplan.domain.DistributionPlanItem.DistributionPlanItemKey;
import com.opsfactor.community.capability.supplyplanning.inventoryplan.domain.InventoryPlanLinha;
import com.opsfactor.community.capability.supplyplanning.inventoryplan.domain.InventoryPlanLinha.InventoryPlanLinhaCompositeKey;
import com.opsfactor.community.capability.supplyplanning.productionplan.domain.ProductionPlanLinha;
import com.opsfactor.community.capability.supplyplanning.productionplan.domain.ProductionPlanLinha.ProductionPlanLinhaCompositeKey;
import com.opsfactor.community.capability.supplyplanning.productionplan.repository.ProductionPlanLinhaDAO;
import com.opsfactor.community.capability.supplyplanning.supplyplan.domain.DemandaDiretaConsideradaLinha;
import com.opsfactor.community.capability.supplyplanning.supplyplan.domain.DemandaDiretaConsideradaLinha.DemandaDiretaConsideradaLinhaCompositeKey;
import com.opsfactor.community.capability.supplyplanning.supplyplan.domain.SupplyPlan;
import com.opsfactor.community.capability.supplyplanning.supplyplan.fileimport.SupplyPlanImportWorkbook.Definition;
import com.opsfactor.community.capability.supplyplanning.supplyplan.fileimport.SupplyPlanImportWorkbook.ImportRow;
import com.opsfactor.community.capability.supplyplanning.supplyplan.repository.DemandaDiretaConsideradaLinhaDAO;
import com.opsfactor.community.capability.supplyplanning.supplyplan.repository.SupplyPlanRepository;
import com.opsfactor.community.platform.calendar.Calendario;
import com.opsfactor.community.platform.utility.Constantes.FirmePlanejado;
import com.opsfactor.community.platform.utility.Constantes.TamanhoBucket;
import com.opsfactor.community.platform.utility.Constantes.TipoPlano;
import jakarta.persistence.EntityManager;
import lombok.RequiredArgsConstructor;
import org.hibernate.Session;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Stream;

/** Creates an immutable execution snapshot from the supplied physical results. */
@Service
@RequiredArgsConstructor
public class SupplyPlanFileImportService {

    private static final int LOOKUP_BATCH_SIZE = 500;
    private static final Definition PRODUCTION = new Definition("Production", List.of(
            "locationId", "materialId", "productionVersionId", "date", "unitId",
            "firmConstrained", "firmUnconstrained", "plannedConstrained", "plannedUnconstrained"));
    private static final Definition DISTRIBUTION = new Definition("Distribution", List.of(
            "originId", "destinationId", "materialId", "shippingDate", "receiptDate", "unitId",
            "firmConstrained", "firmUnconstrained", "plannedConstrained", "plannedUnconstrained"));
    private static final Definition INVENTORY = new Definition("Inventory", List.of(
            "locationId", "materialId", "date", "unitId", "constrained", "unconstrained"));
    private static final Definition FULFILLED_DEMAND = new Definition("FulfilledDemand", List.of(
            "locationId", "materialId", "date", "unitId", "forecastConstrained", "forecastUnconstrained",
            "ordersConstrained", "ordersUnconstrained", "originalForecast", "originalOrders"));

    private final SupplyPlanRepository supplyPlans;
    private final VersaoMalhaRepository networks;
    private final DemandPlanRepository demandPlans;
    private final PerfilExecucaoSupplyPlanRepository profiles;
    private final LocationRepository locations;
    private final ProdutoRepository materials;
    private final UnidadeMedidaRepository units;
    private final VersaoProducaoRepository productionVersions;
    private final ProductionPlanLinhaDAO productionWriter;
    private final DemandaDiretaConsideradaLinhaDAO demandWriter;
    private final EntityManager entityManager;
    private final ObjectProvider<SupplyPlanFreightFileImport> freightImport;
    private final ApplicationEventPublisher events;
    private final ParametrosGlobaisService parametrosGlobaisService;

    /** A committed import can trigger financial processing using the existing task. */
    public record ProfitLossRequested(Long supplyPlanId, String userId) {
    }


    public record PlanMetadata(String description, String referencePeriod,
                               String supplyNetworkVersionId, String executionProfileId, Long demandPlanId) {
    }

    public record PlanFiles(MultipartFile productionFile, MultipartFile distributionFile, MultipartFile freightFile,
                            MultipartFile fulfilledDemandFile, MultipartFile inventoryFile) {
    }

    public record Result(long supplyPlanId) {
    }

    /** Uses the same workbook contract for REST downloads and MCP. */
    public byte[] template(String type) {

        return template(type, Locale.ENGLISH);

    }

    /** Usa o idioma do solicitante para todos os modelos, inclusive frete Enterprise. */
    public byte[] template(String type, Locale locale) {

        return switch (type) {
            case "production" -> SupplyPlanImportWorkbook.template(List.of(PRODUCTION), locale);
            case "distribution" -> SupplyPlanImportWorkbook.template(List.of(DISTRIBUTION), locale);
            case "fulfilled-demand" -> SupplyPlanImportWorkbook.template(List.of(FULFILLED_DEMAND), locale);
            case "inventory" -> SupplyPlanImportWorkbook.template(List.of(INVENTORY), locale);
            case "freight" -> requiredFreightImport().template(locale);
            default -> throw new IllegalArgumentException("Unknown Supply Plan template type: " + type + ".");
        };

    }

    /** Persists all provided result families in one transaction, with the master data resolved in batches. */
    @Transactional
    public Result importPlan(PlanMetadata metadata, PlanFiles files, String userId) {

        return importPlan(metadata, files, userId, Locale.ENGLISH);

    }

    /** Interpreta os títulos no idioma efetivo do usuário antes de persistir o plano. */
    @Transactional
    public Result importPlan(PlanMetadata metadata, PlanFiles files, String userId, Locale locale) {

        if (files.freightFile() != null && files.distributionFile() == null) {
            throw new IllegalArgumentException("Freight workbook requires the Distribution Plan workbook.");
        }
        SupplyPlanFreightFileImport freight = files.freightFile() == null ? null : requiredFreightImport();
        var production = rows(files.productionFile(), PRODUCTION, locale);
        var distribution = rows(files.distributionFile(), DISTRIBUTION, locale);
        var inventory = rows(files.inventoryFile(), INVENTORY, locale);
        var demand = rows(files.fulfilledDemandFile(), FULFILLED_DEMAND, locale);
        if (production.isEmpty() && distribution.isEmpty() && inventory.isEmpty() && demand.isEmpty()) {
            throw new IllegalArgumentException("Select at least one Supply Plan workbook.");
        }

        var allRows = Stream.of(production, distribution, inventory, demand).flatMap(List::stream).toList();
        var data = loadMasterData(allRows, production, distribution);
        SupplyPlan plan = initPlan(metadata, userId);
        Calendario calendar = plan.getPerfilCalendarioSupplyPlan().criarCalendario(plan.getDataInicioPlano());
        boolean useRestricted = switch (plan.getPerfilExecucaoSupplyPlan().getTipoPlanoTrabalho()) {
            case PLANO_RESTRITO -> true;
            case PLANO_IRRESTRITO -> false;
            default -> throw new IllegalArgumentException(
                    "The execution profile's working series must use constrained or unconstrained quantities.");
        };
        var importedProduction = mapRows(production, row -> production(row, plan, calendar, data, useRestricted));
        var importedDistribution = mapRows(distribution, row -> distribution(row, plan, calendar, data, useRestricted));
        var importedInventory = mapRows(inventory, row -> inventory(row, plan, calendar, data, useRestricted));
        var importedDemand = mapRows(demand, row -> demand(row, plan, calendar, data));

        supplyPlans.saveAndFlush(plan);
        // The execution writer may neutralize transacted inputs. These rows are explicit external results.
        if (!importedProduction.isEmpty()) {
            productionWriter.saveInBatch(importedProduction);
        }
        if (!importedDemand.isEmpty()) {
            demandWriter.saveInBatch(importedDemand);
        }
        // New composite keys can use persist directly and avoid SELECTs per row before insert.
        var session = entityManager.unwrap(Session.class);
        Integer previousBatchSize = session.getJdbcBatchSize();
        session.setJdbcBatchSize(LOOKUP_BATCH_SIZE);
        try {
            importedDistribution.forEach(entityManager::persist);
            importedInventory.forEach(entityManager::persist);
            if (freight != null) {
                freight.importFreight(plan, importedDistribution, files.freightFile(), locale);
            }
            entityManager.flush();
        } finally {
            session.setJdbcBatchSize(previousBatchSize);
        }
        if (plan.getPerfilExecucaoSupplyPlan().getGenerateProfitLoss()) {
            // The edition's listener waits for commit before scheduling finance.
            events.publishEvent(new ProfitLossRequested(plan.getId(), userId));
        }
        return new Result(plan.getId());

    }

    private SupplyPlan initPlan(PlanMetadata metadata, String userId) {

        if (metadata.description() == null || metadata.description().isBlank() || metadata.description().strip().length() > 255) {
            throw new IllegalArgumentException("Supply Plan description must contain 1 to 255 characters.");
        }
        if (metadata.supplyNetworkVersionId() == null || metadata.supplyNetworkVersionId().isBlank()) {
            throw new IllegalArgumentException("Supply Network version is required.");
        }
        if (metadata.referencePeriod() == null) {
            throw new IllegalArgumentException("Supply Plan referencePeriod must be an ISO date YYYY-MM-DD.");
        }
        LocalDate reference;
        try {
            reference = LocalDate.parse(metadata.referencePeriod());
        } catch (DateTimeParseException exception) {
            throw new IllegalArgumentException("Supply Plan referencePeriod must be an ISO date YYYY-MM-DD.", exception);
        }
        if (reference.getYear() < 1 || reference.getYear() > 9999) {
            throw new IllegalArgumentException("The reference date is outside the supported date range.");
        }
        var profile = profiles.findById(metadata.executionProfileId() == null ? "" : metadata.executionProfileId())
                .orElseThrow(() -> new IllegalArgumentException("A valid Supply Plan execution profile is required."));
        if (profile.getPerfilCalendario() == null) {
            throw new IllegalArgumentException("The execution profile must have a calendar profile.");
        }
        if (!Set.of(TamanhoBucket.DIARIO, TamanhoBucket.SEMANAL, TamanhoBucket.MENSAL, TamanhoBucket.ANUAL)
                .contains(profile.getPerfilCalendario().getTamanhoBucketPrimeiroPeriodo())) {
            throw new IllegalArgumentException("Date-only workbooks do not support subdaily calendar periods.");
        }
        SupplyPlan plan = new SupplyPlan();
        plan.setImportedFromFiles(true);
        plan.setDescricao(metadata.description().strip());
        plan.setHorarioGeracao(TaskExecutionTime.now(() ->
                parametrosGlobaisService.getParametrosGlobais().getTimeZone()));
        plan.setUsuarioGeradorPlano(userId);
        plan.setDataInicioPlano(reference.atStartOfDay());
        // Preserve the complete profile calendar recipe, including mixed periods.
        plan.setPerfilCalendarioSupplyPlan(profile.getPerfilCalendario().copiarParaSupplyPlan(plan));
        plan.setTamanhoBucket(plan.getPerfilCalendarioSupplyPlan().getTamanhoBucketBase());
        var calendar = plan.getPerfilCalendarioSupplyPlan().criarCalendario(plan.getDataInicioPlano());
        plan.setDataInicioPlano(calendar.getDataHorarioInicial());
        plan.setDataFimPlano(calendar.getDataHorarioFinal());
        plan.setVersaoMalha(networks.findById(metadata.supplyNetworkVersionId())
                .orElseThrow(() -> new IllegalArgumentException("Unknown Supply Network version: " + metadata.supplyNetworkVersionId())));
        plan.setPerfilExecucaoSupplyPlan(profile);
        if (metadata.demandPlanId() != null) {
            plan.setDemandPlan(demandPlans.findById(metadata.demandPlanId())
                    .orElseThrow(() -> new IllegalArgumentException("Unknown Demand Plan: " + metadata.demandPlanId())));
        }
        return plan;

    }

    private ProductionPlanLinha production(ImportRow row, SupplyPlan plan, Calendario calendar, MasterData data, boolean useRestricted) {

        Location location = row.resolve("locationId", data.locations());
        Produto material = row.resolve("materialId", data.materials());
        VersaoProducao version = row.resolve("productionVersionId", data.productionVersions());
        if (!location.equals(version.getLocation()) || !version.getMateriaisOutput().contains(material)) {
            throw row.error("Production version must produce the specified material at the specified location.");
        }
        var item = new ProductionPlanLinha(new ProductionPlanLinhaCompositeKey(plan, location, version,
                version.getRoteiro(), version.getListaTecnica(), material, date(row, "date", calendar)), material);
        item.setUnidadeMedida(row.resolve("unitId", data.units()));
        var quantities = orderQuantities(row, useRestricted);
        item.setQuantidadeOrdemFirmeProducaoRestrita(quantities.firmConstrained());
        item.setQuantidadeOrdemFirmeProducaoIrrestrita(quantities.firmUnconstrained());
        item.setQuantidadeOrdemFirmeProducaoTrabalho(quantities.firmWorking());
        item.setQuantidadeOrdemPlanejadaProducaoRestrita(quantities.plannedConstrained());
        item.setQuantidadeOrdemPlanejadaProducaoIrrestrita(quantities.plannedUnconstrained());
        item.setQuantidadeOrdemPlanejadaProducaoTrabalho(quantities.plannedWorking());
        return item;

    }

    private DistributionPlanItem distribution(ImportRow row, SupplyPlan plan, Calendario calendar, MasterData data, boolean useRestricted) {

        LocalDateTime shipping = date(row, "shippingDate", calendar);
        LocalDateTime receipt = date(row, "receiptDate", calendar);
        if (row.date("shippingDate").isAfter(row.date("receiptDate"))) {
            throw row.error("Receipt date must be on or after shipping date.");
        }
        var item = new DistributionPlanItem(new DistributionPlanItemKey(plan,
                row.resolve("destinationId", data.locations()), row.resolve("originId", data.locations()),
                row.resolve("materialId", data.materials()), shipping, receipt));
        item.setUnidadeMedida(row.resolve("unitId", data.units()));
        var quantities = orderQuantities(row, useRestricted);
        item.setQuantidade(quantities.firmConstrained(), FirmePlanejado.ORDEM, TipoPlano.PLANO_RESTRITO);
        item.setQuantidade(quantities.firmUnconstrained(), FirmePlanejado.ORDEM, TipoPlano.PLANO_IRRESTRITO);
        item.setQuantidade(quantities.firmWorking(), FirmePlanejado.ORDEM, TipoPlano.PLANO_TRABALHO);
        item.setQuantidade(quantities.plannedConstrained(), FirmePlanejado.PLANEJADO, TipoPlano.PLANO_RESTRITO);
        item.setQuantidade(quantities.plannedUnconstrained(), FirmePlanejado.PLANEJADO, TipoPlano.PLANO_IRRESTRITO);
        item.setQuantidade(quantities.plannedWorking(), FirmePlanejado.PLANEJADO, TipoPlano.PLANO_TRABALHO);
        return item;

    }

    private InventoryPlanLinha inventory(ImportRow row, SupplyPlan plan, Calendario calendar, MasterData data, boolean useRestricted) {

        var item = new InventoryPlanLinha(new InventoryPlanLinhaCompositeKey(plan,
                row.resolve("locationId", data.locations()), row.resolve("materialId", data.materials()),
                date(row, "date", calendar)));
        item.setUnidadeMedida(row.resolve("unitId", data.units()));
        double constrained = row.projectedStock("constrained");
        double unconstrained = row.projectedStock("unconstrained");
        item.setQuantidadeEstoqueProjetadoRestrito(constrained);
        item.setQuantidadeEstoqueProjetadoIrrestrito(unconstrained);
        item.setQuantidadeEstoqueProjetadoTrabalho(useRestricted ? constrained : unconstrained);
        return item;

    }

    private DemandaDiretaConsideradaLinha demand(ImportRow row, SupplyPlan plan, Calendario calendar, MasterData data) {

        var item = new DemandaDiretaConsideradaLinha(new DemandaDiretaConsideradaLinhaCompositeKey(plan,
                row.resolve("locationId", data.locations()), row.resolve("materialId", data.materials()),
                date(row, "date", calendar)));
        item.setUnidadeMedida(row.resolve("unitId", data.units()));
        item.setQuantidadeDemandaDiretaPlanoDemandaRestrita(row.quantity("forecastConstrained"));
        item.setQuantidadeDemandaDiretaPlanoDemandaIrrestrita(row.quantity("forecastUnconstrained"));
        item.setQuantidadeDemandaDiretaCarteiraRestrita(row.quantity("ordersConstrained"));
        item.setQuantidadeDemandaDiretaCarteiraIrrestrita(row.quantity("ordersUnconstrained"));
        item.setQuantidadePlanoDemandaOriginal(row.optionalFiniteNumber("originalForecast"));
        item.setQuantidadeCarteiraOriginal(row.optionalQuantity("originalOrders"));
        return item;

    }

    /** Aligns file dates with the established period-end keys used by Supply and freight plans. */
    /** Map each workbook date to the saved calendar without extending its horizon. */
    private LocalDateTime date(ImportRow row, String column, Calendario calendar) {

        if (!calendar.contemData(row.date(column))) {
            throw row.error(column + " is outside the execution profile calendar horizon.");
        }
        return calendar.getUltimaDataHorarioPeriodo(row.date(column));

    }

    private SupplyPlanFreightFileImport requiredFreightImport() {

        return Optional.ofNullable(freightImport.getIfAvailable())
                .orElseThrow(() -> new IllegalArgumentException("Freight workbook requires the Enterprise edition."));

    }

    private static List<ImportRow> rows(MultipartFile file, Definition definition, Locale locale) {

        return file == null ? List.of() : SupplyPlanImportWorkbook.read(file, List.of(definition), locale).get(definition.name());

    }

    private record MasterData(Map<String, Location> locations, Map<String, Produto> materials,
                              Map<String, UnidadeMedida> units, Map<String, VersaoProducao> productionVersions) {
    }

    private MasterData loadMasterData(List<ImportRow> allRows, List<ImportRow> production, List<ImportRow> distribution) {

        Set<String> locationIds = new HashSet<>();
        Set<String> materialIds = new HashSet<>();
        Set<String> unitIds = new HashSet<>();
        Set<String> productionVersionIds = new HashSet<>();
        allRows.forEach(row -> {
            materialIds.add(row.id("materialId"));
            unitIds.add(row.id("unitId"));
            if (!row.sheet().equals(DISTRIBUTION.name())) {
                locationIds.add(row.id("locationId"));
            }
        });
        distribution.forEach(row -> {
            locationIds.add(row.id("originId"));
            locationIds.add(row.id("destinationId"));
        });
        production.forEach(row -> productionVersionIds.add(row.id("productionVersionId")));
        return new MasterData(loadById(locationIds, locations::findAllById, Location::getId),
                loadById(materialIds, materials::findAllById, Produto::getId),
                loadById(unitIds, units::findAllById, UnidadeMedida::getId),
                loadById(productionVersionIds, productionVersions::findAllForSupplyPlanImport, VersaoProducao::getId));

    }

    /** Chunks IN queries for databases with low parameter limits. */
    public static <T> Map<String, T> loadById(Set<String> ids, Function<List<String>, List<T>> load, Function<T, String> id) {

        List<String> keys = new ArrayList<>(ids);
        Map<String, T> result = new HashMap<>();
        for (int start = 0; start < keys.size(); start += LOOKUP_BATCH_SIZE) {
            load.apply(keys.subList(start, Math.min(start + LOOKUP_BATCH_SIZE, keys.size())))
                    .forEach(item -> result.put(id.apply(item), item));
        }
        return result;

    }

    private static <T> List<T> mapRows(List<ImportRow> rows, Function<ImportRow, T> mapper) {

        Set<T> unique = new HashSet<>();
        List<T> result = new ArrayList<>(rows.size());
        for (ImportRow row : rows) {
            T item = mapper.apply(row);
            if (!unique.add(item)) {
                throw row.error("Duplicate key after normalization to the plan's time bucket.");
            }
            result.add(item);
        }
        return result;

    }

    private record OrderQuantities(double firmConstrained, double firmUnconstrained,
                                   double plannedConstrained, double plannedUnconstrained, boolean useRestricted) {

        double firmWorking() {

            return useRestricted ? firmConstrained : firmUnconstrained;

        }

        double plannedWorking() {

            return useRestricted ? plannedConstrained : plannedUnconstrained;

        }

    }

    private static OrderQuantities orderQuantities(ImportRow row, boolean useRestricted) {

        return new OrderQuantities(row.quantity("firmConstrained"), row.quantity("firmUnconstrained"),
                row.quantity("plannedConstrained"), row.quantity("plannedUnconstrained"), useRestricted);

    }

}
