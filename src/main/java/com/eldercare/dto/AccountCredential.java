package com.eldercare.dto;

import com.eldercare.model.Account;

/** An account and its stored password hash. account is null when the role in the database is unknown. */
public record AccountCredential(Account account, String passwordHash) {}
