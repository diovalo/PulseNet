package com.pulsenet.auth;

import org.mapstruct.Mapper;
import org.mapstruct.Mapping;

@Mapper(componentModel = "spring")
public interface SessionMapper {

  /** Clients only ever see the family id, which stays stable across rotations. */
  @Mapping(target = "id", source = "session.familyId")
  @Mapping(target = "lastActiveAt", source = "session.createdAt")
  SessionResponse toResponse(RefreshSession session, boolean current);
}
