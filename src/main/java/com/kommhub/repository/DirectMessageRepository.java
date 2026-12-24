package com.kommhub.repository;

import com.kommhub.model.db.DirectMessage;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

@Repository
public interface DirectMessageRepository extends JpaRepository<DirectMessage, UUID> {

    /** Newest first. One index range per direction: with an OR, the database reads and sorts the whole conversation. */
    @Query(value = """
    SELECT * FROM (
        (SELECT * FROM direct_messages
         WHERE sender_id = :userId AND recipient_id = :partnerId AND sent_at < :cursor AND sent_at > :hiddenBefore
         ORDER BY sent_at DESC LIMIT :limit)
        UNION ALL
        (SELECT * FROM direct_messages
         WHERE sender_id = :partnerId AND recipient_id = :userId AND sent_at < :cursor AND sent_at > :hiddenBefore
         ORDER BY sent_at DESC LIMIT :limit)
    ) conversation
    ORDER BY sent_at DESC
    LIMIT :limit
    """, nativeQuery = true)
    List<DirectMessage> findConversationBeforeCursor(
            @Param("userId") UUID userId,
            @Param("partnerId") UUID partnerId,
            @Param("cursor") LocalDateTime cursor,
            @Param("hiddenBefore") LocalDateTime hiddenBefore,
            @Param("limit") int limit);

    @Query("""
    SELECT m FROM DirectMessage m
    LEFT JOIN FETCH m.reactions
    WHERE m.messageId IN :ids
    """)
    List<DirectMessage> findByIdsWithReactions(@Param("ids") List<UUID> ids);

    /** The newest message with each partner: the partners come from the indexes, and one lookup per direction each. */
    @Query(value = """
    SELECT latest.* FROM (
        SELECT recipient_id AS partner_id FROM direct_messages WHERE sender_id = :userId
        UNION
        SELECT sender_id FROM direct_messages WHERE recipient_id = :userId
    ) partners
    LEFT JOIN dm_conversation_hidden h ON h.user_id = :userId AND h.other_user_id = partners.partner_id
    CROSS JOIN LATERAL (
        SELECT * FROM (
            (SELECT * FROM direct_messages
             WHERE sender_id = :userId AND recipient_id = partners.partner_id
               AND (h.hidden_before IS NULL OR sent_at > h.hidden_before)
             ORDER BY sent_at DESC LIMIT 1)
            UNION ALL
            (SELECT * FROM direct_messages
             WHERE sender_id = partners.partner_id AND recipient_id = :userId
               AND (h.hidden_before IS NULL OR sent_at > h.hidden_before)
             ORDER BY sent_at DESC LIMIT 1)
        ) newest
        ORDER BY sent_at DESC LIMIT 1
    ) latest
    ORDER BY latest.sent_at DESC
    """, nativeQuery = true)
    List<DirectMessage> findLatestMessagePerConversation(@Param("userId") UUID userId);

    @Query("""
    SELECT m FROM DirectMessage m
    WHERE (m.senderId = :userId AND m.recipientId = :partnerId)
       OR (m.senderId = :partnerId AND m.recipientId = :userId)
    """)
    List<DirectMessage> findAllBetweenUsers(@Param("userId") UUID userId, @Param("partnerId") UUID partnerId);
}
