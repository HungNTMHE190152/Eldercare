IF OBJECT_ID(N'dbo.PasswordResetTokens', N'U') IS NULL
BEGIN
    CREATE TABLE dbo.PasswordResetTokens (
        UserID INT NOT NULL PRIMARY KEY REFERENCES dbo.Users(UserID),
        TokenHash CHAR(64) NOT NULL UNIQUE,
        CredentialStamp CHAR(64) NOT NULL,
        RequestedAt DATETIME2 NOT NULL DEFAULT SYSUTCDATETIME(),
        ExpiresAt DATETIME2 NOT NULL
    );
END;
IF COL_LENGTH(N'dbo.PasswordResetTokens', N'Attempts') IS NULL
    ALTER TABLE dbo.PasswordResetTokens ADD Attempts INT NOT NULL DEFAULT 0;
IF COL_LENGTH(N'dbo.PasswordResetTokens', N'ChallengeHash') IS NULL
    ALTER TABLE dbo.PasswordResetTokens ADD ChallengeHash CHAR(64) NULL;
