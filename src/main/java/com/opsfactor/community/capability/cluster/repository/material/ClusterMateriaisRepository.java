package com.opsfactor.community.capability.cluster.repository.material;

import com.opsfactor.community.capability.cluster.repository.ClusterProfileRepository;
import com.opsfactor.community.capability.cluster.repository.ClusterProfilePersistence;
import com.opsfactor.community.capability.configuration.domain.cluster.ClusteringProfile;
import java.util.Optional;
import org.springframework.data.jpa.repository.Query;

import com.opsfactor.community.capability.cluster.domain.produto.MaterialClusterDefinition;
import java.util.List;
import org.springframework.stereotype.Repository;

import org.springframework.cache.annotation.CacheEvict;
import org.springframework.data.jpa.repository.EntityGraph;

/**
 * Repository JPA dos clusters de materiais.
 */
@Repository
public interface ClusterMateriaisRepository extends ClusterProfileRepository<MaterialClusterDefinition>, ClusterProfilePersistence<MaterialClusterDefinition> {

    /**
     * Busca primeiro as raizes unicas e inicializa suas regras em lote na
     * mesma sessao. O resultado do fetch nao e usado como lista de raizes:
     * joins de colecoes podem retornar uma linha por regra no Hibernate.
     */
    @Override
    @org.springframework.transaction.annotation.Transactional(readOnly = true)
    default List<MaterialClusterDefinition> findAllByPerfilClusterizacaoId(String perfilClusterizacaoId) {

        List<MaterialClusterDefinition> clusters = findProfileRoots(perfilClusterizacaoId);
        if (!clusters.isEmpty()) {
            loadProfileRules(perfilClusterizacaoId);
        }
        return clusters;

    }

    @Query("SELECT c FROM MaterialClusterDefinition c WHERE c.perfilClusterizacao.id = :perfilId ORDER BY c.prioridade, c.id")
    List<MaterialClusterDefinition> findProfileRoots(@org.springframework.data.repository.query.Param("perfilId") String perfilClusterizacaoId);

    @Query("SELECT DISTINCT c FROM MaterialClusterDefinition c LEFT JOIN FETCH c.regrasAlocacaoClusterProdutos WHERE c.perfilClusterizacao.id = :perfilId ORDER BY c.prioridade, c.id")
    List<MaterialClusterDefinition> loadProfileRules(@org.springframework.data.repository.query.Param("perfilId") String perfilClusterizacaoId);


    /**
     * Carrega integralmente as regras do cluster selecionado para montagem do
     * resultado de simulacao fora da sessao JPA, em uma unica consulta.
     */
    @Query("SELECT DISTINCT c FROM MaterialClusterDefinition c LEFT JOIN FETCH c.regrasAlocacaoClusterProdutos r LEFT JOIN FETCH r.regraAlocacaoClusterProdutosStatusSet LEFT JOIN FETCH r.regrasAlocacaoClusterProdutosCaracteristicaSet v LEFT JOIN FETCH v.regraAlocacaoClusterProdutosCaracteristicaCompositeKey.caracteristica WHERE c.id = :clusterId AND c.perfilClusterizacao.id = :perfilId")
    Optional<MaterialClusterDefinition> findForSimulation(@org.springframework.data.repository.query.Param("clusterId") Long clusterId, @org.springframework.data.repository.query.Param("perfilId") String perfilId);

    /** Catálogo leve: projeção escalar sem carregar regras, locais ou materiais. */
    interface IdentityView {
        Long getId();
        String getDescricao();
        String getPerfilClusterizacaoId();
    }

    @Query("SELECT c.id AS id, c.descricao AS descricao, c.perfilClusterizacao.id AS perfilClusterizacaoId FROM MaterialClusterDefinition c WHERE c.perfilClusterizacao.id = 'LEGADO'")
    List<IdentityView> findAllProjectedBy();

    @Query("SELECT c.id AS id, c.descricao AS descricao, c.perfilClusterizacao.id AS perfilClusterizacaoId FROM MaterialClusterDefinition c WHERE c.perfilClusterizacao.id = :perfilId")
    List<IdentityView> findAllProjectedByPerfilClusterizacaoId(@org.springframework.data.repository.query.Param("perfilId") String perfilClusterizacaoId);

    Optional<MaterialClusterDefinition> findByPerfilClusterizacaoIdAndDescricao(String perfilClusterizacaoId, String descricao);

    /** Retorna os defaults efetivos de um perfil sem carregar regras. */
    List<MaterialClusterDefinition> findAllByPerfilClusterizacaoIdAndPadraoTrue(String perfilClusterizacaoId);

    /** Compatibilidade somente com o perfil LEGADO, nunca busca global por descrição. */
    @Deprecated
    default Optional<MaterialClusterDefinition> findByDescricao(String descricao) {

        return findByPerfilClusterizacaoIdAndDescricao(ClusteringProfile.ID_LEGADO, descricao);

    }
    @Query("SELECT c FROM MaterialClusterDefinition c WHERE c.perfilClusterizacao.id = 'LEGADO' AND c.padrao = false")
    List<MaterialClusterDefinition> findAllByPadraoIsFalse();

    /**
     * Carrega todos os clusters de materiais com as regras
     * de alocacao, seus status e valores de caracteristica em um unico snapshot administrativo.
     *
     * <p>O mapper da tela percorre tanto as regras quanto seus status. Os dois
     * {@code LEFT JOIN FETCH} evitam uma consulta lazy por cluster/regra sem
     * alterar a projection usada pelos calculos.</p>
     */
    @Query("SELECT DISTINCT cpd FROM MaterialClusterDefinition cpd LEFT JOIN FETCH cpd.regrasAlocacaoClusterProdutos racp LEFT JOIN FETCH racp.regraAlocacaoClusterProdutosStatusSet LEFT JOIN FETCH racp.regrasAlocacaoClusterProdutosCaracteristicaSet racpc LEFT JOIN FETCH racpc.regraAlocacaoClusterProdutosCaracteristicaCompositeKey.caracteristica WHERE cpd.perfilClusterizacao.id = 'LEGADO'")
    List<MaterialClusterDefinition> customFindAllComRegrasAlocacaoEStatusProduto();

    /**
     * Carrega somente clusters nao padrao com as regras e status que a lista
     * de manutencao Community precisa materializar.
     */
    @Query("SELECT DISTINCT cpd FROM MaterialClusterDefinition cpd LEFT JOIN FETCH cpd.regrasAlocacaoClusterProdutos racp LEFT JOIN FETCH racp.regraAlocacaoClusterProdutosStatusSet LEFT JOIN FETCH racp.regrasAlocacaoClusterProdutosCaracteristicaSet racpc LEFT JOIN FETCH racpc.regraAlocacaoClusterProdutosCaracteristicaCompositeKey.caracteristica WHERE cpd.padrao = false AND cpd.perfilClusterizacao.id = 'LEGADO'")
    List<MaterialClusterDefinition> customFindAllByPadraoIsFalseComRegrasAlocacaoEStatusProduto();

    // OVERRIDES SAVE E DELETE PARA @CACHEEVICT -------------------------------------------------------------------------------------------
    // limpa caches dependentes em chamadas de saveAll e deleteAll (cacheEvict nao funciona em metodos @Override dos serviços de integração)
    /**
     * Salva cluster de materiais e invalida snapshots de parametros/cluster e malha.
     */
    @Override
    @CacheEvict(value = {"cadastroEParametrosProjection", "clusterizacaoProjection", "supplyNetworkProjection"}, allEntries = true)
    public <S extends MaterialClusterDefinition> S save(S entity);

    /**
     * Salva clusters de materiais em lote e invalida snapshots de parametros/cluster e malha.
     */
    @Override
    @CacheEvict(value = {"cadastroEParametrosProjection", "clusterizacaoProjection", "supplyNetworkProjection"}, allEntries = true)
    <S extends MaterialClusterDefinition> List<S> saveAll(Iterable<S> entities);

    /**
     * Remove cluster de materiais e invalida snapshots de parametros/cluster e malha.
     */
    @Override
    @CacheEvict(value = {"cadastroEParametrosProjection", "clusterizacaoProjection", "supplyNetworkProjection"}, allEntries = true)
    public void delete(MaterialClusterDefinition entity);

    /**
     * Remove clusters de materiais em lote e invalida snapshots de parametros/cluster e malha.
     */
    @Override
    @CacheEvict(value = {"cadastroEParametrosProjection", "clusterizacaoProjection", "supplyNetworkProjection"}, allEntries = true)
    void deleteAll(Iterable<? extends MaterialClusterDefinition> entities);

}
