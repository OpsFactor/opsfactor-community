package com.opsfactor.community.capability.masterdata.network.supplynetwork.projection;

import com.opsfactor.community.capability.masterdata.production.billofmaterials.domain.BillOfMaterials;
import com.opsfactor.community.capability.masterdata.production.billofmaterials.domain.BillOfMaterialsComponent;
import com.opsfactor.community.capability.masterdata.production.operation.domain.RoutingOperation;
import com.opsfactor.community.capability.masterdata.production.productionresource.domain.ProductionResource;
import com.opsfactor.community.capability.masterdata.production.productionversion.domain.ProductionVersion;
import com.opsfactor.community.capability.masterdata.production.routing.domain.Routing;
import com.opsfactor.community.capability.masterdata.network.location.domain.Location;
import com.opsfactor.community.capability.masterdata.product.material.domain.Material;
import java.util.*;

/**
 * Structural indices shared by all network versions. They include disabled masters.
 * The factory builds these once, before publishing them to the Spring cache.
 * Feasibility, virtual versions and priority belong to each individual network.
 */
public final class ProductionMasterDataProjection {

    List<ProductionResource> resources;
    List<ProductionVersion> versions;
    Map<String, Routing> mapaRoteiros;
    Map<String, BillOfMaterials> mapaListasTecnicas;
    Map<String, Set<RoutingOperation>> mapaOperacoesPorRoteiroId;
    Map<String, Set<BillOfMaterialsComponent>> mapaComponentesPorListaTecnicaId;
    Map<String, Set<Material>> mapaMateriaisInputPorListaTecnicaId;
    Map<ProductionResource,Map<Material,Set<Routing>>> mapaRoteiroSetPorRecursoProdutivoMaterial;
    ProductionVersion versaoProducaoInexistente;
    Map<String, ProductionVersion> mapaVersaoProducaoPorId;
    Map<Location,Map<Material,Set<Routing>>> mapaRoteiroSetPorLocationMaterial;
    Map<Location,Map<Material,Set<BillOfMaterials>>> mapaListaTecnicaSetPorLocationMaterial;

    /** Bind the same canonical headers and child indices without copying their contents. */
    void attachTo(SupplyNetworkProjection network) {

        network.productionMasterDataProjection = this;
        network.mapaRoteiros = mapaRoteiros;
        network.mapaListasTecnicas = mapaListasTecnicas;
        network.mapaOperacoesPorRoteiroId = mapaOperacoesPorRoteiroId;
        network.mapaComponentesPorListaTecnicaId = mapaComponentesPorListaTecnicaId;
        network.mapaMateriaisInputPorListaTecnicaId = mapaMateriaisInputPorListaTecnicaId;
        network.mapaRoteiroSetPorRecursoProdutivoMaterial = mapaRoteiroSetPorRecursoProdutivoMaterial;
        network.versaoProducaoInexistente = versaoProducaoInexistente;
        network.mapaVersaoProducaoPorId = mapaVersaoProducaoPorId;
        network.mapaRoteiroSetPorLocationMaterial = mapaRoteiroSetPorLocationMaterial;
        network.mapaListaTecnicaSetPorLocationMaterial = mapaListaTecnicaSetPorLocationMaterial;

    }

}
