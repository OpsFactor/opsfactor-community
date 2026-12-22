package com.opsfactor.community.capability.configuration.repository.cluster;

import com.opsfactor.community.capability.configuration.domain.cluster.ClusteringProfile;
import org.springframework.data.jpa.repository.JpaRepository;

/** Catálogo de versões explícitas; referências legadas são migradas, nunca criadas em leitura. */
public interface PerfilClusterizacaoRepository extends JpaRepository<ClusteringProfile, String> {
}
