package com.opsfactor.community.capability.cluster.domain.produto;

import com.opsfactor.community.platform.utility.Constantes;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.NoArgsConstructor;

import jakarta.persistence.*;
import java.io.Serializable;

import lombok.NonNull;

@Data @Entity
@AllArgsConstructor @NoArgsConstructor
@EqualsAndHashCode(of = "regraAlocacaoClusterProdutosStatusCompositeKey")
public class MaterialClusterAssignmentRuleStatus implements Serializable {

    @EmbeddedId
    private RegraAlocacaoClusterProdutosStatusCompositeKey regraAlocacaoClusterProdutosStatusCompositeKey;

    @Embeddable 
    @Data 
    @NoArgsConstructor 
    @AllArgsConstructor 
    @EqualsAndHashCode
    public static class RegraAlocacaoClusterProdutosStatusCompositeKey implements Serializable {

        @ManyToOne(optional = false)
        @NonNull
        private MaterialClusterAssignmentRule regraAlocacaoClusterProdutos;
        
        @Enumerated(EnumType.STRING)
        @NonNull
        private Constantes.StatusProduto statusProduto;    
    }
    
    public void setStatusProduto(Constantes.StatusProduto statusProduto) {
        regraAlocacaoClusterProdutosStatusCompositeKey.setStatusProduto(statusProduto);
    }
    
    public void setRegraAlocacaoClusterProdutos(MaterialClusterAssignmentRule regraAlocacaoClusterProdutos) {
        getRegraAlocacaoClusterProdutosStatusCompositeKey().regraAlocacaoClusterProdutos = regraAlocacaoClusterProdutos;
    }
    
    public Constantes.StatusProduto getStatusProduto() {
        return regraAlocacaoClusterProdutosStatusCompositeKey.getStatusProduto();
    }

    public RegraAlocacaoClusterProdutosStatusCompositeKey getCompositeKey(){
        if (regraAlocacaoClusterProdutosStatusCompositeKey == null) regraAlocacaoClusterProdutosStatusCompositeKey = new RegraAlocacaoClusterProdutosStatusCompositeKey();
        return regraAlocacaoClusterProdutosStatusCompositeKey;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof MaterialClusterAssignmentRuleStatus)) return false;
        MaterialClusterAssignmentRuleStatus that = (MaterialClusterAssignmentRuleStatus) o;
        return getCompositeKey().equals(that.getCompositeKey());
    }

    @Override
    public int hashCode() {
        return getCompositeKey().hashCode();
    }
    
    public MaterialClusterAssignmentRule getRegraAlocacaoClusterProdutos() {
        return regraAlocacaoClusterProdutosStatusCompositeKey.getRegraAlocacaoClusterProdutos();
    }
    
}
