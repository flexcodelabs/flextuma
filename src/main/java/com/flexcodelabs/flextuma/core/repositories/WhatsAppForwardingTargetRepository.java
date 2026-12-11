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

    /** The app's active targets that are not switched off for this number. */
    @Query("SELECT t FROM WhatsAppForwardingTarget t WHERE t.metaApp.id = :metaAppId AND t.active = true"
            + " AND :configId NOT MEMBER OF t.excludedConfigIds ORDER BY t.created ASC")
    List<WhatsAppForwardingTarget> findActiveByMetaAppIdForConfig(@Param("metaAppId") UUID metaAppId,
            @Param("configId") UUID configId);

    @Query("SELECT t.id FROM WhatsAppForwardingTarget t WHERE t.metaApp.id = :metaAppId")
    List<UUID> findIdsByMetaAppId(@Param("metaAppId") UUID metaAppId);

    @Modifying
    @Query("DELETE FROM WhatsAppForwardingTarget t WHERE t.config.id = :configId")
    int deleteByConfigId(@Param("configId") UUID configId);

    /** Bulk deletes skip the element collection, so its rows are removed first. */
    @Modifying
    @Query(value = "DELETE FROM whatsapp_forwarding_target_exclusion WHERE target IN"
            + " (SELECT id FROM whatsapp_forwarding_target WHERE meta_app = :metaAppId)", nativeQuery = true)
    int deleteExclusionsByMetaAppId(@Param("metaAppId") UUID metaAppId);

    @Modifying
    @Query(value = "DELETE FROM whatsapp_forwarding_target_exclusion WHERE target = :targetId", nativeQuery = true)
    int deleteExclusionsByTargetId(@Param("targetId") UUID targetId);

    @Modifying
    @Query("DELETE FROM WhatsAppForwardingTarget t WHERE t.metaApp.id = :metaAppId")
    int deleteByMetaAppId(@Param("metaAppId") UUID metaAppId);
}
