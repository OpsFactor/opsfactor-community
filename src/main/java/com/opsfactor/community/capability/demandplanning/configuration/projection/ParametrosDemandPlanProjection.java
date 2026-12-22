package com.opsfactor.community.capability.demandplanning.configuration.projection;

import com.opsfactor.community.capability.cluster.domain.location.ClusterLocations;
import com.opsfactor.community.capability.cluster.domain.produto.MaterialClusterDefinition;
import com.opsfactor.community.capability.configuration.domain.GlobalParameters;
import com.opsfactor.community.capability.demandplanning.configuration.domain.DemandPlanningExecutionProfile;
import com.opsfactor.community.capability.masterdata.network.location.domain.Location;
import com.opsfactor.community.capability.masterdata.product.material.domain.Material;
import com.opsfactor.community.capability.configuration.projection.cluster.ClusterizacaoProjection;
import com.opsfactor.community.capability.demandplanning.configuration.projection.aggregation.ParametrosDemandPlanNivelClusterProjection;
import lombok.Builder;
import lombok.Getter;

import java.util.HashMap;
import java.util.Map;
import java.util.stream.Stream;

@Builder
public class ParametrosDemandPlanProjection {

    @Getter
    DemandPlanningExecutionProfile perfilExecucaoDemandPlan;
    @Getter
    GlobalParameters parametrosGlobais;

    /** Classificação efetiva desta execução; não pertence à rede de supply. */
    @Getter
    ClusterizacaoProjection clusterizacaoProjection;

    Map<ClusterLocations, Map<MaterialClusterDefinition, ParametrosDemandPlanNivelClusterProjection>> mapaParametrosPorClusterLocationsClusterMateriais = new HashMap<>();

    /**
     * Recupera a configuracao efetiva de Demand Planning para a combinacao
     * cluster location / cluster material.
     *
     * <p>O tipo fisico ainda se chama {@link MaterialClusterDefinition}
     * porque a entidade JPA transicional herda de `MaterialCluster`. O
     * parametro local usa a nomenclatura funcional do Community: cluster de
     * materiais.</p>
     */
    public ParametrosDemandPlanNivelClusterProjection getParametrosDemandPlanNivelClusterProjection(
            ClusterLocations clusterLocations,
            MaterialClusterDefinition clusterMateriaisDemandPlanning) {
        return mapaParametrosPorClusterLocationsClusterMateriais
                .getOrDefault(clusterLocations, new HashMap<>())
                .get(clusterMateriaisDemandPlanning);
    }

    public Stream<ParametrosDemandPlanNivelClusterProjection> getStreamParametrosDemandPlanNivelClusterProjection() {
        return mapaParametrosPorClusterLocationsClusterMateriais
                .values()
                .stream()
                .flatMap(subMapa -> subMapa.values().stream());

    }

    public int getNumeroMaximoDiasHistoricoVendasParaForecast() {
        return getStreamParametrosDemandPlanNivelClusterProjection()
                .mapToInt(x -> x.getParametrosGeraisDemandPlanningProjection().diasHistoricosForecastEstatistico)
                .max()
                .orElse(1);
    }

    public ParametrosDemandPlanNivelClusterProjection getParametrosDemandPlanNivelClusterProjection(
            Location location,
            Material material,
            ClusterizacaoProjection clusterizacaoProjection) {

        ClusterLocations clusterLocations = clusterizacaoProjection.getClusterLocationsDeLocation(location);
        MaterialClusterDefinition clusterMateriaisDemandPlanning =
                clusterizacaoProjection.getClusterMateriaisDemandPlanning(material, location);

        return getParametrosDemandPlanNivelClusterProjection(clusterLocations, clusterMateriaisDemandPlanning);

    }

}
