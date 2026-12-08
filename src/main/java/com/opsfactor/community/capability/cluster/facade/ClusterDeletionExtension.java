package com.opsfactor.community.capability.cluster.facade;

/** Extensão de edição para limpar configurações ligadas ao cluster na mesma transação. */
public interface ClusterDeletionExtension {

    void removeDependencies(String clusteringProfileId, long clusterId, boolean location);

}
