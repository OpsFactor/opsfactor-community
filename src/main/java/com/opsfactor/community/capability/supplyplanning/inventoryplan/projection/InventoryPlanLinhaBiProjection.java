package com.opsfactor.community.capability.supplyplanning.inventoryplan.projection;

import com.opsfactor.community.capability.masterdata.network.location.domain.Location;
import com.opsfactor.community.capability.masterdata.product.material.domain.Material;
import com.opsfactor.community.capability.supplyplanning.inventoryplan.domain.InventoryPlanItem;
import com.opsfactor.community.platform.projection.inmemorybi.BIEmMemoria;
import org.javatuples.Pair;

import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.Set;

/** Índice canônico das linhas de estoque da execução heurística. */
public class InventoryPlanLinhaBiProjection {

    private final BIEmMemoria<InventoryPlanItem> biEmMemoria = new BIEmMemoria<>(InventoryPlanItem.class);

    public InventoryPlanLinhaBiProjection() {

        biEmMemoria.addObjectAttribute("location", Location.class, InventoryPlanItem::getLocation, true);
        biEmMemoria.addObjectAttribute("material", Material.class, InventoryPlanItem::getProduto, true);
        biEmMemoria.addLocalDateTimeAttribute("dataReferencia", InventoryPlanItem::getDataReferencia, true);

    }

    /** Adiciona a linha física uma única vez; igualdade segue a chave composta. */
    public void addDadoAoBI(InventoryPlanItem inventoryPlanLinha) {

        if (!biEmMemoria.contains(inventoryPlanLinha)) {
            biEmMemoria.addElementoNoBI(inventoryPlanLinha);
        }

    }

    public Set<InventoryPlanItem> getInventoryPlanLinhas(Location location, Collection<Material> materiais) {

        Set<Material> materiaisSet = new LinkedHashSet<>(materiais);
        return biEmMemoria.getWhereEquals(Pair.with("location", location)).stream()
                .filter(inventoryPlanLinha -> materiaisSet.contains(inventoryPlanLinha.getProduto()))
                .collect(java.util.stream.Collectors.toCollection(LinkedHashSet::new));

    }

    public Set<InventoryPlanItem> getTodosInventoryPlanLinhas() {

        return biEmMemoria.getAllRecords().stream()
                .collect(java.util.stream.Collectors.toCollection(LinkedHashSet::new));

    }

}
