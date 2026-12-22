package com.opsfactor.community.capability.masterdata.classification.characteristic.domain;

import com.opsfactor.community.capability.masterdata.product.material.domain.Material;

import java.util.List;
import java.util.stream.Collectors;

/**
 * Contrato Community para características públicas de material.
 *
 * <p>{@link MaterialCharacteristic} representa o catálogo dinâmico e
 * {@link CaracteristicaProdutoId} preserva a dimensão técnica do ID.</p>
 */
public interface CaracteristicaProdutoInterface extends CaracteristicaInterface {

    public String getValorCaracteristicaDeProduto(Material material);

    public default List<String> getValoresCaracteristicaDeListaProdutos(List<Material> produtos) {

        return produtos.stream()
                .map(p -> getValorCaracteristicaDeProduto(p))
                .distinct()
                .collect(Collectors.toList());

    }

}
