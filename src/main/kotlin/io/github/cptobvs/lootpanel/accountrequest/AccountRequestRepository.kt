package io.github.cptobvs.lootpanel.accountrequest

import jakarta.persistence.LockModeType
import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.data.jpa.repository.Lock
import org.springframework.data.jpa.repository.Modifying
import org.springframework.data.jpa.repository.Query
import org.springframework.transaction.annotation.Transactional
import java.time.Instant

interface AccountRequestRepository : JpaRepository<AccountRequest, String> {
    /** Two admins may answer at the same moment. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select r from AccountRequest r where r.id = :id")
    fun findLockedById(id: String): AccountRequest?

    fun findFirstByTypeAndUsernameIgnoreCase(type: AccountRequestType, username: String): AccountRequest?

    fun countByType(type: AccountRequestType): Long

    fun countByUserId(userId: String): Long

    fun findAllByOrderByCreatedAt(): List<AccountRequest>

    @Modifying
    @Query("delete from AccountRequest r where r.userId = :userId")
    fun deleteByUserId(userId: String): Int

    @Modifying
    @Transactional
    @Query("delete from AccountRequest r where r.createdAt < :time")
    fun deleteBefore(time: Instant): Int
}
