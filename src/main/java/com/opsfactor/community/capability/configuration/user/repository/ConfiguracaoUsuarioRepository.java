package com.opsfactor.community.capability.configuration.user.repository;


import com.opsfactor.community.capability.configuration.user.domain.UserConfiguration;
import java.util.List;
import java.util.Set;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

/**
 * Repository JPA de ConfiguracaoUsuarioRepository.
 */
@Repository
public interface ConfiguracaoUsuarioRepository extends JpaRepository<UserConfiguration,UserConfiguration.ConfiguracaoUsuarioCompositeKey> {
	
    public List<UserConfiguration> findByConfiguracaoUsuarioCompositeKeyUserId(String userId);
    
    public List<UserConfiguration> findByConfiguracaoUsuarioCompositeKeyUserIdAndConfiguracaoUsuarioCompositeKeyTemaIn(String userId, Set<String> temas);
    public List<UserConfiguration> findByConfiguracaoUsuarioCompositeKeyUserIdAndConfiguracaoUsuarioCompositeKeyTema(String userId, String tema);
        
}
