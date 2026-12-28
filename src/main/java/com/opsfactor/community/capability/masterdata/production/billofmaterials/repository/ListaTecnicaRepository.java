package com.opsfactor.community.capability.masterdata.production.billofmaterials.repository;

import com.opsfactor.community.capability.masterdata.product.material.domain.Material;
import com.opsfactor.community.capability.masterdata.network.location.domain.Location;
import com.opsfactor.community.capability.masterdata.production.billofmaterials.domain.BillOfMaterials;
import java.util.Collection;
import org.springframework.stereotype.Repository;

import java.util.List;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/**
 * Repository JPA de ListaTecnicaRepository.
 */
@Repository
public interface ListaTecnicaRepository extends JpaRepository<BillOfMaterials,String> {

    /**
     * Carrega a fotografia administrativa completa das listas técnicas.
     *
     * <p>A listagem da SPA consulta location, material de saída e unidade
     * cadastrada/elegível para cada BOM. O fetch único evita consultas lazy
     * adicionais por linha durante a validação e o mapeamento do DTO.</p>
     */
    @Query("SELECT DISTINCT lt FROM BillOfMaterials lt "
            + "LEFT JOIN FETCH lt.location "
            + "LEFT JOIN FETCH lt.materialOutput "
            + "LEFT JOIN FETCH lt.unidadeMedidaMaterialOutput")
    List<BillOfMaterials> customFindAllWithLocationMaterialOutputAndUnidadeMedidaMaterialOutput();

    /**
     * Carrega BOMs do recorte material/location com componentes e unidades já
     * inicializados para a projection da malha de suprimentos.
     */
    @Query("SELECT DISTINCT lt FROM BillOfMaterials lt "
            + "LEFT JOIN FETCH lt.location "
            + "LEFT JOIN FETCH lt.materialOutput "
            + "LEFT JOIN FETCH lt.unidadeMedidaMaterialOutput "
            + "LEFT JOIN FETCH lt.listaTecnicaComponenteSet ltc "
            + "LEFT JOIN FETCH ltc.listaTecnicaComponenteCompositeKey.materialComponente "
            + "LEFT JOIN FETCH ltc.unidadeMedidaMaterialComponente "
            + "WHERE lt.location IN :locations "
            + "AND lt.materialOutput IN :materiais")
    public List<BillOfMaterials> customFindAllByLocationInAndMaterialOutputInFetchListaTecnicaComponente(
            @Param("locations") Collection<Location> locations,
            @Param("materiais") Collection<Material> materiais);

    /**
     * Carrega BOMs de qualquer subtipo por location com componentes e unidades
     * já inicializados para a projection canônica.
     */
    @Query("SELECT DISTINCT lt FROM BillOfMaterials lt "
            + "LEFT JOIN FETCH lt.location "
            + "LEFT JOIN FETCH lt.materialOutput "
            + "LEFT JOIN FETCH lt.unidadeMedidaMaterialOutput "
            + "LEFT JOIN FETCH lt.listaTecnicaComponenteSet ltc "
            + "LEFT JOIN FETCH ltc.listaTecnicaComponenteCompositeKey.materialComponente "
            + "LEFT JOIN FETCH ltc.unidadeMedidaMaterialComponente "
            + "WHERE lt.location IN :locations")
    List<BillOfMaterials> customFindAllByLocationInFetchListaTecnicaComponente(
            @Param("locations") Collection<Location> locations);

    // OVERRIDES SAVE E DELETE PARA @CACHEEVICT -------------------------------------------------------------------------------------------
    // limpa caches dependentes em chamadas de saveAll e deleteAll (cacheEvict nao funciona em metodos @Override dos serviços de integração)
    /**
     * Salva lista tecnica e invalida snapshot da malha de suprimentos.
     */
    @Override
    @CacheEvict(value = {"supplyNetworkProjection", "productionMasterDataProjection"}, allEntries = true, cacheResolver = "supplyNetworkCacheInvalidation")
    public <S extends BillOfMaterials> S save(S entity);

    /**
     * Salva listas tecnicas em lote e invalida snapshot da malha de suprimentos.
     */
    @Override
    @CacheEvict(value = {"supplyNetworkProjection", "productionMasterDataProjection"}, allEntries = true, cacheResolver = "supplyNetworkCacheInvalidation")
    <S extends BillOfMaterials> List<S> saveAll(Iterable<S> entities);

    /**
     * Remove lista tecnica e invalida snapshot da malha de suprimentos.
     */
    @Override
    @CacheEvict(value = {"supplyNetworkProjection", "productionMasterDataProjection"}, allEntries = true, cacheResolver = "supplyNetworkCacheInvalidation")
    public void delete(BillOfMaterials entity);

    /**
     * Remove listas tecnicas em lote e invalida snapshot da malha de suprimentos.
     */
    @Override
    @CacheEvict(value = {"supplyNetworkProjection", "productionMasterDataProjection"}, allEntries = true, cacheResolver = "supplyNetworkCacheInvalidation")
    void deleteAll(Iterable<? extends BillOfMaterials> entities);


    @Override
    @CacheEvict(value = {"supplyNetworkProjection", "productionMasterDataProjection"}, allEntries = true, cacheResolver = "supplyNetworkCacheInvalidation")
    void deleteAllInBatch(Iterable<BillOfMaterials> entities);


    @Override
    @CacheEvict(value = {"supplyNetworkProjection", "productionMasterDataProjection"}, allEntries = true, cacheResolver = "supplyNetworkCacheInvalidation")
    void deleteInBatch(Iterable<BillOfMaterials> entities);

}
