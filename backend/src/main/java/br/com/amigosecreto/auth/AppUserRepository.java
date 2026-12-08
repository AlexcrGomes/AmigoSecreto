package br.com.amigosecreto.auth;

import jakarta.persistence.LockModeType;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/** Buscas por e-mail esperam o valor já normalizado ({@link AppUser#normalizeEmail}). */
public interface AppUserRepository extends JpaRepository<AppUser, UUID> {

    Optional<AppUser> findByEmail(String email);

    boolean existsByEmail(String email);

    /**
     * {@code SELECT … FOR UPDATE} da conta pelo e-mail normalizado: serializa os pedidos de redefinição da
     * mesma conta. A conta é sempre bloqueada antes do pedido (research R66).
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select u from AppUser u where u.email = :email")
    Optional<AppUser> findByEmailForUpdate(@Param("email") String email);

    /** Como {@link #findByEmailForUpdate}, pelo ID: usado na confirmação, antes de reler o pedido. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select u from AppUser u where u.id = :id")
    Optional<AppUser> findByIdForUpdate(@Param("id") UUID id);
}
