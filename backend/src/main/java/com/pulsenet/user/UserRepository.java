package com.pulsenet.user;

import java.util.Optional;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface UserRepository extends JpaRepository<User, Long> {

  @EntityGraph(attributePaths = "roles")
  Optional<User> findByUsername(String username);

  @EntityGraph(attributePaths = "roles")
  Optional<User> findByEmail(String email);

  @EntityGraph(attributePaths = "roles")
  Optional<User> findWithRolesById(Long id);

  boolean existsByUsername(String username);

  boolean existsByEmail(String email);

  @Query("select u.status from User u where u.id = :id")
  Optional<UserStatus> findStatus(Long id);
}
