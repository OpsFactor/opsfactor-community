package com.opsfactor.community.capability.masterdata.production.productionresource.repository;

import com.opsfactor.community.capability.masterdata.network.location.domain.Location;
import com.opsfactor.community.capability.masterdata.production.productionresource.domain.ProductionResource;
import java.util.Collection;
import org.springframework.stereotype.Repository;

import java.util.List;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/**
 * Repository JPA de RecursoProdutivoRepository.
 */
@Repository
public interface RecursoProdutivoRepository extends JpaRepository<ProductionResource,String> {
    List<ProductionResource> findAll();

    /**
     * Carrega a fotografia administrativa dos recursos produtivos com a
     * location usada pela listagem Community.
     *
     * <p>O mapper e a validacao da borda consultam a chave da location de cada
     * recurso. O fetch unico evita uma consulta lazy adicional por recurso na
     * listagem administrativa.</p>
     */
    @Query("SELECT DISTINCT rp FROM ProductionResource rp "
            + "LEFT JOIN FETCH rp.location")
    List<ProductionResource> customFindAllWithLocation();

    /**
     * Remove recursos produtivos associados as locations informadas.
     */
    @CacheEvict(value = {"supplyNetworkProjection", "productionMasterDataProjection"}, allEntries = true, cacheResolver = "supplyNetworkCacheInvalidation")
    void removeByLocationIn(Collection<Location> locations);

    @Query("SELECT DISTINCT rp FROM ProductionResource rp "
            + "LEFT JOIN FETCH rp.disponibilidadesRecursoProdutivo cl "
            + "WHERE rp.location IN :locations")
    public List<ProductionResource> customFindByLocationIn(@Param("locations") Collection<Location> locations);

    // OVERRIDES SAVE E DELETE PARA @CACHEEVICT -------------------------------------------------------------------------------------------
    // limpa caches dependentes em chamadas de saveAll e deleteAll (cacheEvict nao funciona em metodos @Override dos serviços de integração)
    /**
     * Salva recurso produtivo e invalida snapshot da malha de suprimentos.
     */
    @Override
    @CacheEvict(value = {"supplyNetworkProjection", "productionMasterDataProjection"}, allEntries = true, cacheResolver = "supplyNetworkCacheInvalidation")
    public <S extends ProductionResource> S save(S entity);

    /**
     * Salva recursos produtivos em lote e invalida snapshot da malha de suprimentos.
     */
    @Override
    @CacheEvict(value = {"supplyNetworkProjection", "productionMasterDataProjection"}, allEntries = true, cacheResolver = "supplyNetworkCacheInvalidation")
    <S extends ProductionResource> List<S> saveAll(Iterable<S> entities);

    /**
     * Remove recurso produtivo e invalida snapshot da malha de suprimentos.
     */
    @Override
    @CacheEvict(value = {"supplyNetworkProjection", "productionMasterDataProjection"}, allEntries = true, cacheResolver = "supplyNetworkCacheInvalidation")
    public void delete(ProductionResource entity);

    /**
     * Remove recursos produtivos em lote e invalida snapshot da malha de suprimentos.
     */
    @Override
    @CacheEvict(value = {"supplyNetworkProjection", "productionMasterDataProjection"}, allEntries = true, cacheResolver = "supplyNetworkCacheInvalidation")
    void deleteAll(Iterable<? extends ProductionResource> entities);


    @Override
    @CacheEvict(value = {"supplyNetworkProjection", "productionMasterDataProjection"}, allEntries = true, cacheResolver = "supplyNetworkCacheInvalidation")
    void deleteAllInBatch(Iterable<ProductionResource> entities);


    @Override
    @CacheEvict(value = {"supplyNetworkProjection", "productionMasterDataProjection"}, allEntries = true, cacheResolver = "supplyNetworkCacheInvalidation")
    void deleteInBatch(Iterable<ProductionResource> entities);

}
