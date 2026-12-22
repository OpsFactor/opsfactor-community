package com.opsfactor.community.capability.supplyplanning.supplyplan.fileimport;

import java.time.ZoneId;
import com.opsfactor.community.capability.configuration.service.ParametrosGlobaisService;
import com.opsfactor.community.capability.configuration.domain.GlobalParameters;
import com.opsfactor.community.capability.demandplanning.demandplan.repository.DemandPlanRepository;
import com.opsfactor.community.capability.masterdata.calendar.profile.domain.SimpleCalendarProfile;
import com.opsfactor.community.capability.supplyplanning.configuration.domain.SupplyPlanExecutionProfile;
import com.opsfactor.community.platform.utility.Constantes.TamanhoBucket;
import com.opsfactor.community.capability.masterdata.measurement.unitofmeasure.domain.UnitOfMeasure;
import com.opsfactor.community.capability.masterdata.measurement.unitofmeasure.repository.UnidadeMedidaRepository;
import com.opsfactor.community.capability.masterdata.network.location.domain.Location;
import com.opsfactor.community.capability.masterdata.network.location.repository.LocationRepository;
import com.opsfactor.community.capability.masterdata.network.supplynetwork.domain.SupplyNetworkVersion;
import com.opsfactor.community.capability.masterdata.network.supplynetwork.repository.VersaoMalhaRepository;
import com.opsfactor.community.capability.masterdata.product.material.domain.Material;
import com.opsfactor.community.capability.masterdata.product.material.repository.ProdutoRepository;
import com.opsfactor.community.capability.masterdata.production.productionversion.repository.VersaoProducaoRepository;
import com.opsfactor.community.capability.supplyplanning.configuration.repository.PerfilExecucaoSupplyPlanRepository;
import com.opsfactor.community.capability.supplyplanning.distributionplan.domain.DistributionPlanItem;
import com.opsfactor.community.capability.supplyplanning.inventoryplan.domain.InventoryPlanItem;
import com.opsfactor.community.capability.supplyplanning.productionplan.repository.ProductionPlanLinhaDAO;
import com.opsfactor.community.capability.supplyplanning.supplyplan.domain.ConsideredDirectDemandItem;
import com.opsfactor.community.capability.supplyplanning.supplyplan.domain.SupplyPlan;
import com.opsfactor.community.capability.supplyplanning.supplyplan.facade.dto.VersaoSupplyPlanDTO;
import com.opsfactor.community.capability.supplyplanning.supplyplan.fileimport.SupplyPlanFileImportService.PlanFiles;
import com.opsfactor.community.capability.supplyplanning.supplyplan.fileimport.SupplyPlanFileImportService.PlanMetadata;
import com.opsfactor.community.capability.supplyplanning.supplyplan.fileimport.SupplyPlanFileImportService.ProfitLossRequested;
import com.opsfactor.community.capability.supplyplanning.supplyplan.repository.DemandaDiretaConsideradaLinhaDAO;
import com.opsfactor.community.capability.supplyplanning.supplyplan.repository.SupplyPlanRepository;
import jakarta.persistence.EntityManager;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.hibernate.Session;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Captor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.mock.web.MockMultipartFile;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/** Covers imported quantities, period normalization and validation before the first write. */
@ExtendWith(MockitoExtension.class)
class SupplyPlanFileImportServiceTest {

    @Mock private SupplyPlanRepository plans;
    @Mock private VersaoMalhaRepository networks;
    @Mock private DemandPlanRepository demandPlans;
    @Mock private PerfilExecucaoSupplyPlanRepository profiles;
    @Mock private LocationRepository locations;
    @Mock private ProdutoRepository materials;
    @Mock private UnidadeMedidaRepository units;
    @Mock private VersaoProducaoRepository productionVersions;
    @Mock private ProductionPlanLinhaDAO productionWriter;
    @Mock private DemandaDiretaConsideradaLinhaDAO demandWriter;
    @Mock private EntityManager entityManager;
    @Mock private Session session;
    @Mock private ObjectProvider<SupplyPlanFreightFileImport> freight;
    @Mock private ApplicationEventPublisher events;
    private SupplyPlanFileImportService service;
    @Captor private ArgumentCaptor<Collection<ConsideredDirectDemandItem>> demandRows;

    private final PlanMetadata metadata = new PlanMetadata("External plan", "2026-11-01",
            "MAIN", "PROFILE", null);

    @BeforeEach
    void setupMasterData() {

        var parametrosGlobaisService = mock(ParametrosGlobaisService.class);
        var parametrosGlobais = new GlobalParameters();
        parametrosGlobais.setTimeZone("Asia/Singapore");
        when(parametrosGlobaisService.getParametrosGlobais()).thenReturn(parametrosGlobais);
        service = new SupplyPlanFileImportService(plans, networks, demandPlans, profiles, locations, materials, units,
                productionVersions, productionWriter, demandWriter, entityManager, freight, events, parametrosGlobaisService);
        var network = new SupplyNetworkVersion();
        network.setId("MAIN");
        var origin = new Location();
        origin.setId("O");
        var destination = new Location();
        destination.setId("D");
        var material = new Material();
        material.setId("SKU");
        var unit = new UnitOfMeasure();
        unit.setId("EA");
        when(networks.findById("MAIN")).thenReturn(Optional.of(network));
        var profile = new SupplyPlanExecutionProfile();
        profile.setId("PROFILE");
        profile.setModoExecucao(SupplyPlanExecutionProfile.ModoExecucao.HEURISTICO);
        profile.setPerfilCalendario(new SimpleCalendarProfile("CALENDAR", TamanhoBucket.MENSAL, 2));
        when(profiles.findById("PROFILE")).thenReturn(Optional.of(profile));
        when(locations.findAllById(any())).thenReturn(List.of(origin, destination));
        when(materials.findAllById(any())).thenReturn(List.of(material));
        when(units.findAllById(any())).thenReturn(List.of(unit));

    }

    @Test
    void savesBothSeriesUsingExecutionProfileCalendar() throws Exception {

        when(entityManager.unwrap(Session.class)).thenReturn(session);
        when(plans.saveAndFlush(any())).thenAnswer(call -> {
            SupplyPlan plan = call.getArgument(0);
            plan.setId(9L);
            return plan;
        });
        var distribution = workbook("distribution", List.of(
                List.of("O", "D", "SKU", "2026-11-01", "2026-12-05", "EA", 3, 4, 5, 6)));
        var demand = workbook("fulfilled-demand", List.of(
                List.of("D", "SKU", "2026-12-02", "EA", 7, 9, 2, 3, 11)));
        var inventory = workbook("inventory", List.of(
                List.of("D", "SKU", "2026-12-02", "EA", -4, 2)));

        ZoneId operationalZone = ZoneId.of("Asia/Singapore");
        LocalDateTime beforeImport = LocalDateTime.now(operationalZone);
        var result = service.importPlan(metadata, new PlanFiles(null, distribution, null, demand, inventory), "planner");

        assertThat(result.supplyPlanId()).isEqualTo(9);
        var destinationTransfer = ArgumentCaptor.forClass(DistributionPlanItem.class);
        verify(entityManager).persist(destinationTransfer.capture());
        var line = destinationTransfer.getValue();
        assertThat(line.getSupplyPlan().getHorarioGeracao())
                .isBetween(beforeImport, LocalDateTime.now(operationalZone));
        assertThat(line.getDataExpedicao()).isEqualTo(LocalDateTime.of(2026, 11, 30, 23, 59, 59));
        assertThat(line.getDataRecebimento()).isEqualTo(LocalDateTime.of(2026, 12, 31, 23, 59, 59));
        assertThat(line.getQuantidadeOrdemFirmeRestrita()).isEqualTo(3);
        assertThat(line.getQuantidadeOrdemFirmeIrrestrita()).isEqualTo(4);
        assertThat(line.getQuantidadeOrdemPlanejadaTrabalho()).isEqualTo(5);
        assertThat(line.getSupplyPlan().getDataFimPlano()).isEqualTo(line.getDataRecebimento());
        assertThat(new VersaoSupplyPlanDTO(line.getSupplyPlan()).getImportedFromFiles()).isTrue();
        verify(demandWriter).saveInBatch(demandRows.capture());
        var demandLine = demandRows.getValue().iterator().next();
        assertThat(demandLine.getQuantidadeDemandaDiretaPlanoDemandaRestrita()).isEqualTo(7);
        assertThat(demandLine.getQuantidadeDemandaDiretaCarteiraIrrestrita()).isEqualTo(3);
        assertThat(demandLine.getQuantidadePlanoDemandaOriginal()).isEqualTo(11);
        var inventoryLine = ArgumentCaptor.forClass(InventoryPlanItem.class);
        verify(entityManager).persist(inventoryLine.capture());
        assertThat(inventoryLine.getValue().getQuantidadeEstoqueProjetadoTrabalho()).isEqualTo(-4);
        verifyNoInteractions(productionWriter, demandPlans, freight, events);

    }

    @Test
    void preservesSignedOriginalForecastWhenImportingAPlan() throws Exception {

        when(entityManager.unwrap(Session.class)).thenReturn(session);
        when(plans.saveAndFlush(any())).thenAnswer(call -> {
            SupplyPlan plan = call.getArgument(0);
            plan.setId(9L);
            return plan;
        });
        var demand = workbook("fulfilled-demand", List.of(
                List.of("D", "SKU", "2026-12-02", "EA", 0, 0, 0, 0, -1)));

        service.importPlan(metadata, new PlanFiles(null, null, null, demand, null), "planner");

        verify(demandWriter).saveInBatch(demandRows.capture());
        var line = demandRows.getValue().iterator().next();
        assertThat(line.getQuantidadePlanoDemandaOriginal()).isEqualTo(-1);
        assertThat(line.getQuantidadeDemandaDiretaPlanoDemandaIrrestrita()).isZero();
        assertThat(line.getQuantidadeDemandaDiretaPlanoDemandaRestrita()).isZero();

    }

    @Test
    void requestsProfitLossForTheImportedPlanWhenEnabled() throws Exception {

        profiles.findById("PROFILE").orElseThrow().setGenerateProfitLoss(true);
        when(entityManager.unwrap(Session.class)).thenReturn(session);
        when(plans.saveAndFlush(any())).thenAnswer(call -> {
            SupplyPlan plan = call.getArgument(0);
            plan.setId(9L);
            return plan;
        });
        var distribution = workbook("distribution", List.of(
                List.of("O", "D", "SKU", "2026-11-01", "2026-12-05", "EA", 3, 4, 5, 6)));
        service.importPlan(metadata, new PlanFiles(null, distribution, null, null, null), "planner");

        verify(events).publishEvent(new ProfitLossRequested(9L, "planner"));

    }

    @Test
    void annualCalendarNormalizesAllRowsToAnnualEnd() throws Exception {

        var annual = new SupplyPlanExecutionProfile();
        annual.setId("PROFILE");
        annual.setModoExecucao(SupplyPlanExecutionProfile.ModoExecucao.HEURISTICO);
        annual.setPerfilCalendario(new SimpleCalendarProfile("YEAR", TamanhoBucket.ANUAL, 1));
        when(profiles.findById("PROFILE")).thenReturn(Optional.of(annual));
        when(entityManager.unwrap(Session.class)).thenReturn(session);
        when(plans.saveAndFlush(any())).thenAnswer(call -> {
            SupplyPlan plan = call.getArgument(0);
            plan.setId(9L);
            return plan;
        });
        var annualMetadata = new PlanMetadata("Annual", "2026-01-01", "MAIN", "PROFILE", null);
        var distribution = workbook("distribution", List.of(
                List.of("O", "D", "SKU", "2026-11-01", "2026-12-05", "EA", 3, 4, 5, 6)));
        service.importPlan(annualMetadata, new PlanFiles(null, distribution, null, null, null), "planner");
        var line = ArgumentCaptor.forClass(DistributionPlanItem.class);
        verify(entityManager).persist(line.capture());
        assertThat(line.getValue().getDataRecebimento()).isEqualTo(LocalDateTime.of(2026, 12, 31, 23, 59, 59));
        assertThat(line.getValue().getSupplyPlan().getTamanhoBucket()).isEqualTo(TamanhoBucket.ANUAL);

    }

    @Test
    void rejectsDuplicateRowsAfterBucketNormalizationBeforeWriting() throws Exception {

        var inventory = workbook("inventory", List.of(
                List.of("D", "SKU", "2026-11-02", "EA", 1, 2),
                List.of("D", "SKU", "2026-11-22", "EA", 3, 4)));

        assertThatThrownBy(() -> service.importPlan(metadata, new PlanFiles(null, null, null, null, inventory), "planner"))
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("Inventory row 3: Duplicate key");
        verifyNoInteractions(plans, entityManager, productionWriter, demandWriter);

    }

    private MockMultipartFile workbook(String type, List<List<Object>> rows) throws IOException {

        try (var workbook = new XSSFWorkbook(new ByteArrayInputStream(service.template(type)));
             var output = new ByteArrayOutputStream()) {
            for (int rowNumber = 0; rowNumber < rows.size(); rowNumber++) {
                var row = workbook.getSheetAt(0).createRow(rowNumber + 1);
                var values = rows.get(rowNumber);
                for (int column = 0; column < values.size(); column++) {
                    var cell = row.createCell(column);
                    if (values.get(column) instanceof Number numeric) {
                        cell.setCellValue(numeric.doubleValue());
                    } else {
                        cell.setCellValue(values.get(column).toString());
                    }
                }
            }
            workbook.write(output);
            return new MockMultipartFile(type, type + ".xlsx",
                    "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet", output.toByteArray());
        }

    }

}
