package com.opsfactor.community.capability.cluster.repository.material;

import com.opsfactor.community.capability.cluster.repository.ClusterProfileRepository;
import com.opsfactor.community.capability.cluster.repository.ClusterProfilePersistence;
import com.opsfactor.community.capability.configuration.domain.cluster.ClusteringProfile;
import java.util.Optional;
import org.springframework.data.jpa.repository.Query;

import com.opsfactor.community.capability.cluster.domain.produto.MaterialCluster;
import java.util.List;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.stereotype.Repository;

/**
 * Repository JPA de ClusterProdutosRepository.
 */
@Repository
public interface ClusterProdutosRepository extends ClusterProfileRepository<MaterialCluster>, ClusterProfilePersistence<MaterialCluster> {

    /**
     * Busca primeiro as raizes unicas e inicializa suas regras em lote na
     * mesma sessao. O resultado do fetch nao e usado como lista de raizes:
     * joins de colecoes podem retornar uma linha por regra no Hibernate.
     */
    @Override
    @org.springframework.transaction.annotation.Transactional(readOnly = true)
    default List<MaterialCluster> findAllByPerfilClusterizacaoId(String perfilClusterizacaoId) {

        List<MaterialCluster> clusters = findProfileRoots(perfilClusterizacaoId);
        if (!clusters.isEmpty()) {
            loadProfileRules(perfilClusterizacaoId);
        }
        return clusters;

    }

    @Query("SELECT c FROM MaterialCluster c WHERE c.perfilClusterizacao.id = :perfilId ORDER BY c.prioridade, c.id")
    List<MaterialCluster> findProfileRoots(@org.springframework.data.repository.query.Param("perfilId") String perfilClusterizacaoId);

    @Query("SELECT DISTINCT c FROM MaterialCluster c LEFT JOIN FETCH c.regrasAlocacaoClusterProdutos WHERE c.perfilClusterizacao.id = :perfilId ORDER BY c.prioridade, c.id")
    List<MaterialCluster> loadProfileRules(@org.springframework.data.repository.query.Param("perfilId") String perfilClusterizacaoId);

    MaterialCluster findByPerfilClusterizacaoIdAndDescricao(String perfilClusterizacaoId, String descricao);

    /** Compatibilidade somente com o perfil LEGADO, nunca busca global por descrição. */
    @Deprecated
    default MaterialCluster findByDescricao(String descricao) {

        return findByPerfilClusterizacaoIdAndDescricao(ClusteringProfile.ID_LEGADO, descricao);

    }


    // OVERRIDES SAVE E DELETE PARA @CACHEEVICT -------------------------------------------------------------------------------------------
    // limpa caches dependentes em chamadas de saveAll e deleteAll (cacheEvict nao funciona em metodos @Override dos serviços de integração)
    /**
     * Salva cluster de materiais e invalida snapshots de parametros/cluster e malha.
     */
    @Override
    @CacheEvict(value = {"cadastroEParametrosProjection", "clusterizacaoProjection", "supplyNetworkProjection"}, allEntries = true)
    public <S extends MaterialCluster> S save(S entity);

    /**
     * Salva clusters de materiais em lote e invalida snapshots de parametros/cluster e malha.
     */
    @Override
    @CacheEvict(value = {"cadastroEParametrosProjection", "clusterizacaoProjection", "supplyNetworkProjection"}, allEntries = true)
    <S extends MaterialCluster> List<S> saveAll(Iterable<S> entities);

    /**
     * Remove cluster de materiais e invalida snapshots de parametros/cluster e malha.
     */
    @Override
    @CacheEvict(value = {"cadastroEParametrosProjection", "clusterizacaoProjection", "supplyNetworkProjection"}, allEntries = true)
    public void delete(MaterialCluster entity);

    /**
     * Remove clusters de materiais em lote e invalida snapshots de parametros/cluster e malha.
     */
    @Override
    @CacheEvict(value = {"cadastroEParametrosProjection", "clusterizacaoProjection", "supplyNetworkProjection"}, allEntries = true)
    void deleteAll(Iterable<? extends MaterialCluster> entities);

}
