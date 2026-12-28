package com.opsfactor.community.capability.masterdata.production.billofmaterials.repository;

import com.opsfactor.community.capability.masterdata.product.material.domain.Material;
import com.opsfactor.community.capability.masterdata.network.location.domain.Location;
import com.opsfactor.community.capability.masterdata.production.billofmaterials.domain.BillOfMaterialsComponent;
import java.util.Collection;
import org.springframework.stereotype.Repository;

import java.util.List;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

/**
 * Repository JPA de ListaTecnicaComponenteRepository.
 */
@Repository
public interface ListaTecnicaComponenteRepository extends JpaRepository<BillOfMaterialsComponent,BillOfMaterialsComponent.ListaTecnicaComponenteCompositeKey> {
    List<BillOfMaterialsComponent> findAll();

    /**
     * Carrega o snapshot administrativo dos componentes de BOM com todas as
     * associações consumidas pelo DTO Community.
     *
     * <p>A listagem acessa a BOM, o material componente e a unidade cadastrada
     * de cada linha. Os fetch joins evitam que esse mapeamento transforme uma
     * única listagem em consultas adicionais por componente.</p>
     */
    @Query("SELECT ltc FROM BillOfMaterialsComponent ltc "
            + "LEFT JOIN FETCH ltc.listaTecnicaComponenteCompositeKey.listaTecnica lt "
            + "LEFT JOIN FETCH ltc.listaTecnicaComponenteCompositeKey.materialComponente mc "
            + "LEFT JOIN FETCH ltc.unidadeMedidaMaterialComponente")
    List<BillOfMaterialsComponent> customFindAll();

    List<BillOfMaterialsComponent> findAllByListaTecnicaComponenteCompositeKeyListaTecnicaLocationInAndListaTecnicaComponenteCompositeKeyListaTecnicaMaterialOutputIn(
            Collection<Location> locations, Collection<Material> produtos);

    List<BillOfMaterialsComponent> findAllByListaTecnicaComponenteCompositeKeyListaTecnicaIdIn(Collection<String> idsListasTecnicas);

    // OVERRIDES SAVE E DELETE PARA @CACHEEVICT -------------------------------------------------------------------------------------------
    // limpa caches dependentes em chamadas de saveAll e deleteAll (cacheEvict nao funciona em metodos @Override dos serviços de integração)
    /**
     * Salva componente de lista tecnica e invalida snapshot da malha de suprimentos.
     */
    @Override
    @CacheEvict(value = {"supplyNetworkProjection", "productionMasterDataProjection"}, allEntries = true, cacheResolver = "supplyNetworkCacheInvalidation")
    public <S extends BillOfMaterialsComponent> S save(S entity);

    /**
     * Salva componentes de lista tecnica em lote e invalida snapshot da malha de suprimentos.
     */
    @Override
    @CacheEvict(value = {"supplyNetworkProjection", "productionMasterDataProjection"}, allEntries = true, cacheResolver = "supplyNetworkCacheInvalidation")
    <S extends BillOfMaterialsComponent> List<S> saveAll(Iterable<S> entities);

    /**
     * Remove componente de lista tecnica e invalida snapshot da malha de suprimentos.
     */
    @Override
    @CacheEvict(value = {"supplyNetworkProjection", "productionMasterDataProjection"}, allEntries = true, cacheResolver = "supplyNetworkCacheInvalidation")
    public void delete(BillOfMaterialsComponent entity);

    /**
     * Remove componentes de lista tecnica em lote e invalida snapshot da malha de suprimentos.
     */
    @Override
    @CacheEvict(value = {"supplyNetworkProjection", "productionMasterDataProjection"}, allEntries = true, cacheResolver = "supplyNetworkCacheInvalidation")
    void deleteAll(Iterable<? extends BillOfMaterialsComponent> entities);


    @Override
    @CacheEvict(value = {"supplyNetworkProjection", "productionMasterDataProjection"}, allEntries = true, cacheResolver = "supplyNetworkCacheInvalidation")
    void deleteAllInBatch(Iterable<BillOfMaterialsComponent> entities);


    @Override
    @CacheEvict(value = {"supplyNetworkProjection", "productionMasterDataProjection"}, allEntries = true, cacheResolver = "supplyNetworkCacheInvalidation")
    void deleteInBatch(Iterable<BillOfMaterialsComponent> entities);

}
