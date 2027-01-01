package com.pulsenet.user;

import java.util.Collection;
import java.util.Set;
import org.springframework.data.jpa.repository.JpaRepository;

public interface RoleRepository extends JpaRepository<Role, Short> {
  Set<Role> findByNameIn(Collection<String> names);
}
