package io.github.cptobvs.lootpanel.common

import jakarta.persistence.Id
import jakarta.persistence.MappedSuperclass
import jakarta.persistence.PostLoad
import jakarta.persistence.PostPersist
import org.springframework.data.domain.Persistable
import java.util.UUID

/** Entity whose id is set by the application. Tells Spring Data whether to insert or to update. */
@MappedSuperclass
abstract class BaseEntity : Persistable<String> {
    @Id
    private var id: String = UUID.randomUUID().toString()

    @Transient
    @jakarta.persistence.Transient
    private var isNew = true

    override fun getId(): String = id

    override fun isNew(): Boolean = isNew

    @PostLoad
    @PostPersist
    fun markAsStored() {
        isNew = false
    }

    override fun equals(other: Any?) = other is BaseEntity && other.id == id

    override fun hashCode() = id.hashCode()
}
