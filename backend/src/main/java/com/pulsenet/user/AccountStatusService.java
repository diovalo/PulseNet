package com.pulsenet.user;

import com.pulsenet.common.cache.CacheInvalidator;
import com.pulsenet.common.cache.CacheNames;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.stereotype.Service;

/** Consulted on every authenticated request, therefore cached. */
@Service
public class AccountStatusService {

  private final UserRepository users;
  private final CacheInvalidator invalidator;

  public AccountStatusService(UserRepository users, CacheInvalidator invalidator) {
    this.users = users;
    this.invalidator = invalidator;
  }

  @Cacheable(cacheNames = CacheNames.ACCOUNT_STATUS, key = "#userId")
  public AccountStatus statusOf(long userId) {
    return new AccountStatus(users.findStatus(userId).orElse(UserStatus.DEACTIVATED));
  }

  public void changed(User user) {
    invalidator.evict(CacheNames.ACCOUNT_STATUS, user.getId());
    invalidator.evict(CacheNames.PROFILES, user.getUsername());
  }
}
