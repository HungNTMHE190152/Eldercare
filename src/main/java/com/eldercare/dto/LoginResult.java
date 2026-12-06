package com.eldercare.dto;

import com.eldercare.model.Account;

public record LoginResult(Account account, String passwordStamp) {}
