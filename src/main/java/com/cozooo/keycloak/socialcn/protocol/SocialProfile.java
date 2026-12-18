package com.cozooo.keycloak.socialcn.protocol;

import com.fasterxml.jackson.databind.node.ObjectNode;

/** Sanitised profile projection: only allowed provider fields, never an email address. */
public record SocialProfile(String openId, String unionId, String nickname, String avatarUrl, ObjectNode mapperProfile) {}
