package com.flexcodelabs.flextuma.core.repositories;

import com.flexcodelabs.flextuma.core.entities.whatsapp.WhatsAppForwardingTarget;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.UUID;

@Repository
public interface WhatsAppForwardingTargetRepository extends BaseRepository<WhatsAppForwardingTarget, UUID>,
        JpaSpecificationExecutor<WhatsAppForwardingTarget> {

    @Query("SELECT t FROM WhatsAppForwardingTarget t WHERE t.config.id = :configId AND t.active = true ORDER BY t.created ASC")
    List<WhatsAppForwardingTarget> findActiveByConfigId(@Param("configId") UUID configId);

    @Query("SELECT t FROM WhatsAppForwardingTarget t WHERE t.metaApp.id = :metaAppId AND t.active = true ORDER BY t.created ASC")
    List<WhatsAppForwardingTarget> findActiveByMetaAppId(@Param("metaAppId") UUID metaAppId);

    @Query("SELECT t.id FROM WhatsAppForwardingTarget t WHERE t.metaApp.id = :metaAppId")
    List<UUID> findIdsByMetaAppId(@Param("metaAppId") UUID metaAppId);

    @Modifying
    @Query("DELETE FROM WhatsAppForwardingTarget t WHERE t.config.id = :configId")
    int deleteByConfigId(@Param("configId") UUID configId);

    @Modifying
    @Query("DELETE FROM WhatsAppForwardingTarget t WHERE t.metaApp.id = :metaAppId")
    int deleteByMetaAppId(@Param("metaAppId") UUID metaAppId);
}
