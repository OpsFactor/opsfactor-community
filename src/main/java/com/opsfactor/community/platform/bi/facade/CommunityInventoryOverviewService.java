package com.opsfactor.community.platform.bi.facade;

import com.opsfactor.community.capability.masterdata.inventory.inventorypolicy.projection.PoliticaEstoquesProjection;
import com.opsfactor.community.capability.masterdata.measurement.unitofmeasure.domain.UnitOfMeasure;
import com.opsfactor.community.capability.masterdata.network.location.domain.Location;
import com.opsfactor.community.capability.masterdata.network.location.domain.LocationAbstract.TipoLocation;
import com.opsfactor.community.capability.supplyplanning.inventoryplan.domain.InventoryPlanItem;
import com.opsfactor.community.capability.masterdata.product.material.domain.Material;
import com.opsfactor.community.capability.configuration.projection.parametros.CadastroEParametrosProjection;
import com.opsfactor.community.capability.supplyplanning.supplyplan.projection.SupplyPlanningProjection;
import com.opsfactor.community.capability.supplyplanning.engine.SupplyPlanning;
import com.opsfactor.community.platform.bi.service.CommunityInventoryOverviewCoverageCalculator;
import com.opsfactor.community.platform.bi.service.CommunityInventoryOverviewProjectionLoader;
import com.opsfactor.community.platform.bi.service.CommunityInventoryOverviewProjectionLoader.CommunityInventoryOverviewProjectionContext;
import com.opsfactor.community.platform.bi.facade.dto.CommunityInventoryOverviewDTO;
import com.opsfactor.community.platform.bi.facade.dto.CommunityInventoryOverviewMaterialLocationDetailDTO;
import com.opsfactor.community.platform.bi.facade.dto.CommunityInventoryOverviewPeriodDTO;
import com.opsfactor.community.platform.bi.facade.dto.CommunityInventoryOverviewSelectionDTO;
import com.opsfactor.community.platform.calendar.Calendario;
import com.opsfactor.community.platform.utility.Constantes;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

/**
 * Publica a visão física do estoque projetado e seu esgotamento agregado.
 *
 * <p>Não há cálculo por SKU de cobertura nem leitura adicional durante o
 * loop: a série é agregada na UOM solicitada a partir da projection única do
 * Supply Plan e então convertida para Days of Supply.</p>
 */
@Service
public class CommunityInventoryOverviewService {

    private static final Constantes.TipoPlano CONSTRAINED = Constantes.TipoPlano.PLANO_RESTRITO;
    private static final Constantes.TipoPlano UNCONSTRAINED = Constantes.TipoPlano.PLANO_IRRESTRITO;

    /** Materializa o recorte físico indexado antes de calcular a visão de estoque. */
    @Autowired
    private CommunityInventoryOverviewProjectionLoader inventoryOverviewProjectionLoader;

    /** Materializa as séries restrita e irrestrita do recorte físico Community. */
    public CommunityInventoryOverviewDTO getInventoryOverview(CommunityInventoryOverviewSelectionDTO selectionDTO) {

        return getInventoryOverviewPhysicalRead(selectionDTO).inventoryOverview();

    }

    /**
     * Expõe a fotografia física já calculada para overlays Enterprise do mesmo
     * request, sem repetir a carga batch de Supply Planning.
     *
     * <p>O tipo retornado contém somente o recorte Community e seus índices
     * transitórios. Ele não introduz dependência inversa nem dados privados no
     * Community.</p>
     */
    public CommunityInventoryOverviewPhysicalRead getInventoryOverviewPhysicalRead(
            CommunityInventoryOverviewSelectionDTO selectionDTO) {

        CommunityInventoryOverviewProjectionContext projectionContext = inventoryOverviewProjectionLoader.load(selectionDTO);
        Calendario calendar = projectionContext.calendar();
        int firstFuturePeriod = calendar.getPosicaoPeriodoPresente();
        int finalFuturePeriod = calendar.getPosicaoPeriodoFinalFuturo();
        int numberOfDisplayedPeriods = finalFuturePeriod - firstFuturePeriod + 1;
        StockCompositionSeries composition = new StockCompositionSeries(numberOfDisplayedPeriods);
        double[] constrainedStock = new double[numberOfDisplayedPeriods];
        double[] unconstrainedStock = new double[numberOfDisplayedPeriods];
        double[] constrainedConsumption = new double[numberOfDisplayedPeriods];
        double[] unconstrainedConsumption = new double[numberOfDisplayedPeriods];
        double[] daysByPeriod = new double[numberOfDisplayedPeriods];
        List<Double> daysInPeriod = new ArrayList<>();
        List<CommunityInventoryOverviewMaterialLocationDetailDTO> materialLocationDetails = new ArrayList<>();

        for (int period = firstFuturePeriod; period <= finalFuturePeriod; period++) {

            double days = calendar.getNumeroDiasNoPeriodo(period);
            daysByPeriod[period - firstFuturePeriod] = days;
            daysInPeriod.add(days);
        }

        for (Location location : projectionContext.eligibleLocations()) {

            SupplyPlanningProjection locationProjection = projectionContext.supplyPlanningBiProjection()
                    .getSupplyPlanningProjection(location, projectionContext.materialProjection());
            CadastroEParametrosProjection clusterAndParametersProjection = locationProjection
                    .getSupplyNetworkProjection()
                    .getCadastroEParametrosProjection();
            for (Material material : projectionContext.materialProjection().getMateriaisAtivos()) {

                if (!clusterAndParametersProjection.isDfuAtiva(material, location)) {
                    continue;
                }
                CommunityInventoryOverviewMaterialLocationDetailDTO materialLocationDetail = getMaterialLocationDetail(
                        locationProjection,
                        material,
                        projectionContext,
                        firstFuturePeriod,
                        finalFuturePeriod);
                materialLocationDetails.add(materialLocationDetail);
                addToAggregate(constrainedStock, materialLocationDetail.constrainedProjectedStock());
                addToAggregate(unconstrainedStock, materialLocationDetail.unconstrainedProjectedStock());
                addToAggregate(constrainedConsumption, materialLocationDetail.constrainedConsumption());
                addToAggregate(unconstrainedConsumption, materialLocationDetail.unconstrainedConsumption());
                composition.add(materialLocationDetail);
            }
        }

        double[] constrainedCoverageDays = CommunityInventoryOverviewCoverageCalculator.calculateCoverageDays(
                constrainedStock,
                constrainedConsumption,
                daysByPeriod,
                selectionDTO.postHorizonPolicy());
        double[] unconstrainedCoverageDays = CommunityInventoryOverviewCoverageCalculator.calculateCoverageDays(
                unconstrainedStock,
                unconstrainedConsumption,
                daysByPeriod,
                selectionDTO.postHorizonPolicy());
        CommunityInventoryOverviewDTO inventoryOverview = new CommunityInventoryOverviewDTO(
                projectionContext.targetUnitOfMeasure().getId(),
                getPeriodDTOs(
                        calendar,
                        firstFuturePeriod,
                        constrainedStock,
                        unconstrainedStock,
                        constrainedCoverageDays,
                        unconstrainedCoverageDays,
                        composition),
                daysInPeriod,
                materialLocationDetails);
        return new CommunityInventoryOverviewPhysicalRead(inventoryOverview, projectionContext);

    }

    /** Soma estoque fechado e somente os dois fluxos físicos que o consomem. */
    private CommunityInventoryOverviewMaterialLocationDetailDTO getMaterialLocationDetail(
            SupplyPlanningProjection locationProjection,
            Material material,
            CommunityInventoryOverviewProjectionContext projectionContext,
            int firstFuturePeriod,
            int finalFuturePeriod) {

        int numberOfDisplayedPeriods = finalFuturePeriod - firstFuturePeriod + 1;
        StockCompositionSeries composition = new StockCompositionSeries(numberOfDisplayedPeriods);
        double[] constrainedStock = new double[numberOfDisplayedPeriods];
        double[] unconstrainedStock = new double[numberOfDisplayedPeriods];
        double[] constrainedConsumption = new double[numberOfDisplayedPeriods];
        double[] unconstrainedConsumption = new double[numberOfDisplayedPeriods];

        for (int period = firstFuturePeriod; period <= finalFuturePeriod; period++) {

            int displayedPeriodIndex = period - firstFuturePeriod;
            Optional<InventoryPlanItem> inventoryLine = locationProjection.getInventoryPlanLinha(period, material);
            if (inventoryLine.isPresent()) {
                InventoryPlanItem line = inventoryLine.get();
                UnitOfMeasure targetUnit = projectionContext.targetUnitOfMeasure();
                UnitOfMeasure sourceUnit = line.getUnidadeMedida(
                        locationProjection.getCadastroEParametrosProjection().getParametrosGlobais());
                double conversion = locationProjection.getConversaoUnidadeMedidaProjection()
                        .getConversaoParaUnidadeDestino(material, sourceUnit, targetUnit);
                double constrainedFree = line.getQuantidadeEstoqueProjetado(CONSTRAINED) * conversion;
                double unconstrainedFree = line.getQuantidadeEstoqueProjetado(UNCONSTRAINED) * conversion;
                constrainedStock[displayedPeriodIndex] = constrainedFree;
                unconstrainedStock[displayedPeriodIndex] = unconstrainedFree;
                composition.blockedStock[displayedPeriodIndex] =
                        Objects.requireNonNullElse(line.getQuantidadeEstoqueBloqueado(), 0.0) * conversion;
                composition.committedStock[displayedPeriodIndex] =
                        Objects.requireNonNullElse(line.getQuantidadeEstoqueEmpenhado(), 0.0) * conversion;
                composition.constrainedPhysicalStock[displayedPeriodIndex] =
                        line.getQuantidadeEstoqueFisicoProjetado(CONSTRAINED) * conversion;
                composition.unconstrainedPhysicalStock[displayedPeriodIndex] =
                        line.getQuantidadeEstoqueFisicoProjetado(UNCONSTRAINED) * conversion;
                FreeStockClassification constrained = classifyFreeStock(constrainedFree,
                        constrainedFree > 0
                                ? getMaximumStock(locationProjection, material, period, CONSTRAINED, line, conversion, targetUnit)
                                : null);
                FreeStockClassification unconstrained = classifyFreeStock(unconstrainedFree,
                        unconstrainedFree > 0
                                ? getMaximumStock(locationProjection, material, period, UNCONSTRAINED, line, conversion, targetUnit)
                                : null);
                composition.constrainedHealthyStock[displayedPeriodIndex] = constrained.healthy();
                composition.constrainedExcessStock[displayedPeriodIndex] = constrained.excess();
                composition.constrainedUnclassifiedStock[displayedPeriodIndex] = constrained.unclassified();
                composition.unconstrainedHealthyStock[displayedPeriodIndex] = unconstrained.healthy();
                composition.unconstrainedExcessStock[displayedPeriodIndex] = unconstrained.excess();
                composition.unconstrainedUnclassifiedStock[displayedPeriodIndex] = unconstrained.unclassified();
            }
            constrainedConsumption[displayedPeriodIndex] += getStockConsumption(
                    locationProjection,
                    period,
                    material,
                    Constantes.TipoPlano.PLANO_RESTRITO,
                    projectionContext);
            unconstrainedConsumption[displayedPeriodIndex] += getStockConsumption(
                    locationProjection,
                    period,
                    material,
                    Constantes.TipoPlano.PLANO_IRRESTRITO,
                    projectionContext);
        }

        return new CommunityInventoryOverviewMaterialLocationDetailDTO(
                locationProjection.getLocation().getId(),
                locationProjection.getLocation().getDescricao(),
                material.getId(),
                material.getDescricao(),
                getLocationCharacteristicValues(locationProjection.getLocation(), projectionContext),
                getMaterialCharacteristicValues(material, projectionContext),
                constrainedStock,
                unconstrainedStock,
                constrainedConsumption,
                unconstrainedConsumption,
                composition.constrainedPhysicalStock,
                composition.unconstrainedPhysicalStock,
                composition.blockedStock,
                composition.committedStock,
                composition.constrainedHealthyStock,
                composition.unconstrainedHealthyStock,
                composition.constrainedExcessStock,
                composition.unconstrainedExcessStock,
                composition.constrainedUnclassifiedStock,
                composition.unconstrainedUnclassifiedStock);

    }

    /**
     * Preserva o máximo efetivo salvo na rodada quando disponível. As linhas sem
     * máximo salvo recompõem o limite em quantidade a partir da política vigente
     * e dos fluxos gravados na rodada. O fechamento final pode ficar sem teto em dias.
     */
    private Double getMaximumStock(
            SupplyPlanningProjection projection,
            Material material,
            int period,
            Constantes.TipoPlano planType,
            InventoryPlanItem inventoryLine,
            double conversion,
            UnitOfMeasure targetUnit) {

        Location location = projection.getLocation();
        if (location.getTipoLocation() != TipoLocation.INTERNA) {
            return null;
        }
        double savedMaximum = planType == CONSTRAINED
                ? inventoryLine.getQuantidadeEstoqueMaximoRestrito() : inventoryLine.getQuantidadeEstoqueMaximoIrrestrito();
        if (savedMaximum > 0) {
            return savedMaximum * conversion;
        }
        PoliticaEstoquesProjection policy = projection.getPoliticaEstoquesProjection();
        if (!policy.temLimiteEstoqueCadastrado(period, material, location)) {
            return null;
        }
        if (inventoryLine.possuiEstoqueMaximoGravado(planType)) {
            return 0.0;
        }

        return getMaximumFromPolicy(projection, material, location, period, planType, targetUnit, policy);

    }

    /** Usa a mesma cobertura do Supply Plan para converter a política em dias em quantidade. */
    private Double getMaximumFromPolicy(
            SupplyPlanningProjection projection,
            Material material,
            Location location,
            int period,
            Constantes.TipoPlano planType,
            UnitOfMeasure targetUnit,
            PoliticaEstoquesProjection policy) {

        double safetyStock = policy.getSNPEstoqueSegurancaDrpOuTargetKanban(period, material, location);
        double maximumStock = policy.getSNPEstoqueMaximoDrp(period, material, location);
        var profile = projection.getPerfilExecucaoSupplyPlanConsiderado();
        boolean useMaximum = profile.getTrataPoliticaEstoqueComoDrp(location)
                || policy.getSNPModeloReabastecimento(period, material, location) != Constantes.SNPModeloReabastecimento.DRP;
        double limit = switch (profile.getModeloEstoqueTarget()) {
            case MIN_MAX -> useMaximum ? Math.max(maximumStock, safetyStock) : safetyStock;
            case ESTOQUE_MEDIO -> (safetyStock + maximumStock) / 2;
        };
        if (limit == 0) {
            return 0.0;
        }
        UnitOfMeasure planningUnit = projection.getCadastroEParametrosProjection()
                .getSNPUnidadeMedidaPadrao(material, location);
        if (policy.getSNPModeloCalculoSafetyStock(period, material, location) == Constantes.SNPCalculoSafetyStock.DAYS) {
            if (period >= projection.getCalendario().getPosicaoPeriodoFinalFuturo()) {
                return null;
            }
            limit = SupplyPlanning.getQuantidadeRelativaACoberturaEstoqueEmDias(
                    period, limit, location, material, planType, planningUnit, projection);
        }
        return limit * projection.getConversaoUnidadeMedidaProjection()
                .getConversaoParaUnidadeDestino(material, planningUnit, targetUnit);

    }

    /** O excesso é medido na DFU antes da soma. Falta de saldo ou de limite fica visível no residual. */
    static FreeStockClassification classifyFreeStock(double freeStock, Double maximumStock) {

        if (!Double.isFinite(freeStock)) {
            throw new IllegalStateException("Inventory Overview free stock must be finite: " + freeStock);
        }
        if (maximumStock != null && (!Double.isFinite(maximumStock) || maximumStock < 0)) {
            throw new IllegalStateException("Inventory Overview maximum stock must be finite and non-negative: " + maximumStock);
        }
        if (freeStock < 0 || maximumStock == null) {
            return new FreeStockClassification(0, 0, freeStock);
        }
        double healthy = Math.min(freeStock, maximumStock);
        return new FreeStockClassification(healthy, freeStock - healthy, 0);

    }

    record FreeStockClassification(double healthy, double excess, double unclassified) {
    }

    /** Adds one already-materialized physical series to the report aggregate without another projection read. */
    private static void addToAggregate(double[] aggregate, double[] materialLocationSeries) {

        for (int periodIndex = 0; periodIndex < aggregate.length; periodIndex++) {

            aggregate[periodIndex] += materialLocationSeries[periodIndex];
        }

    }

    /** Includes only assigned values; a characteristic can legitimately not apply to a given location. */
    private Map<String, String> getLocationCharacteristicValues(
            Location location,
            CommunityInventoryOverviewProjectionContext projectionContext) {

        Map<String, String> values = new LinkedHashMap<>();
        projectionContext.locationCharacteristics().forEach((characteristicId, characteristic) ->
                characteristic.findValorCaracteristicaDeLocation(location)
                        .ifPresent(value -> values.put(characteristicId, value)));
        return values;

    }

    /** Includes only assigned values; a characteristic can legitimately not apply to a given material. */
    private Map<String, String> getMaterialCharacteristicValues(
            Material material,
            CommunityInventoryOverviewProjectionContext projectionContext) {

        Map<String, String> values = new LinkedHashMap<>();
        projectionContext.materialCharacteristics().forEach((characteristicId, characteristic) ->
                characteristic.findValorCaracteristicaDeProduto(material)
                        .ifPresent(value -> values.put(characteristicId, value)));
        return values;

    }

    /**
     * Exclui deliberadamente demanda indireta e transferências: ambas não são
     * consumo final do saldo da location observada.
     */
    private double getStockConsumption(
            SupplyPlanningProjection locationProjection,
            int period,
            Material material,
            Constantes.TipoPlano planType,
            CommunityInventoryOverviewProjectionContext projectionContext) {

        return SupplyPlanning.getDemandaDiretaConsideradaParaEstoqueProjetado(
                locationProjection,
                period,
                material,
                planType,
                projectionContext.targetUnitOfMeasure())
                + locationProjection.getQuantidadeMaterialInputConsumidoNoProductionPlan(
                        period,
                        material,
                        Constantes.FirmePlanejado.TOTAL,
                        planType,
                        projectionContext.targetUnitOfMeasure());

    }

    /** Empacota cada bucket completo, preservando períodos zerados para a leitura temporal. */
    private List<CommunityInventoryOverviewPeriodDTO> getPeriodDTOs(
            Calendario calendar,
            int firstFuturePeriod,
            double[] constrainedStock,
            double[] unconstrainedStock,
            double[] constrainedCoverageDays,
            double[] unconstrainedCoverageDays,
            StockCompositionSeries composition) {

        List<CommunityInventoryOverviewPeriodDTO> periods = new ArrayList<>();
        for (int displayedPeriodIndex = 0; displayedPeriodIndex < constrainedStock.length; displayedPeriodIndex++) {

            int calendarPeriod = firstFuturePeriod + displayedPeriodIndex;
            periods.add(new CommunityInventoryOverviewPeriodDTO(
                    calendar.getListaDatasHorarios().get(calendarPeriod),
                    constrainedStock[displayedPeriodIndex],
                    unconstrainedStock[displayedPeriodIndex],
                    constrainedCoverageDays[displayedPeriodIndex],
                    unconstrainedCoverageDays[displayedPeriodIndex],
                    composition.constrainedPhysicalStock[displayedPeriodIndex],
                    composition.unconstrainedPhysicalStock[displayedPeriodIndex],
                    composition.blockedStock[displayedPeriodIndex],
                    composition.committedStock[displayedPeriodIndex],
                    composition.constrainedHealthyStock[displayedPeriodIndex],
                    composition.unconstrainedHealthyStock[displayedPeriodIndex],
                    composition.constrainedExcessStock[displayedPeriodIndex],
                    composition.unconstrainedExcessStock[displayedPeriodIndex],
                    composition.constrainedUnclassifiedStock[displayedPeriodIndex],
                    composition.unconstrainedUnclassifiedStock[displayedPeriodIndex]));
        }
        return periods;

    }

    /** Séries de composição na unidade do relatório, acumuladas sem misturar limites entre DFUs. */
    private static final class StockCompositionSeries {
        private final double[] constrainedPhysicalStock;
        private final double[] unconstrainedPhysicalStock;
        private final double[] blockedStock;
        private final double[] committedStock;
        private final double[] constrainedHealthyStock;
        private final double[] unconstrainedHealthyStock;
        private final double[] constrainedExcessStock;
        private final double[] unconstrainedExcessStock;
        private final double[] constrainedUnclassifiedStock;
        private final double[] unconstrainedUnclassifiedStock;

        private StockCompositionSeries(int numberOfPeriods) {

            constrainedPhysicalStock = new double[numberOfPeriods];
            unconstrainedPhysicalStock = new double[numberOfPeriods];
            blockedStock = new double[numberOfPeriods];
            committedStock = new double[numberOfPeriods];
            constrainedHealthyStock = new double[numberOfPeriods];
            unconstrainedHealthyStock = new double[numberOfPeriods];
            constrainedExcessStock = new double[numberOfPeriods];
            unconstrainedExcessStock = new double[numberOfPeriods];
            constrainedUnclassifiedStock = new double[numberOfPeriods];
            unconstrainedUnclassifiedStock = new double[numberOfPeriods];

        }

        private void add(CommunityInventoryOverviewMaterialLocationDetailDTO detail) {

            addToAggregate(constrainedPhysicalStock, detail.constrainedPhysicalStock());
            addToAggregate(unconstrainedPhysicalStock, detail.unconstrainedPhysicalStock());
            addToAggregate(blockedStock, detail.blockedStock());
            addToAggregate(committedStock, detail.committedStock());
            addToAggregate(constrainedHealthyStock, detail.constrainedHealthyStock());
            addToAggregate(unconstrainedHealthyStock, detail.unconstrainedHealthyStock());
            addToAggregate(constrainedExcessStock, detail.constrainedExcessStock());
            addToAggregate(unconstrainedExcessStock, detail.unconstrainedExcessStock());
            addToAggregate(constrainedUnclassifiedStock, detail.constrainedUnclassifiedStock());
            addToAggregate(unconstrainedUnclassifiedStock, detail.unconstrainedUnclassifiedStock());

        }
    }

    /** Resultado físico e contexto transitório reutilizável apenas no overlay da mesma requisição. */
    public record CommunityInventoryOverviewPhysicalRead(
            CommunityInventoryOverviewDTO inventoryOverview,
            CommunityInventoryOverviewProjectionContext projectionContext) {
    }

}
