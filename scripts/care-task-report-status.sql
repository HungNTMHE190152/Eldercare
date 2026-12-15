/* Keep the CareTasks state constraint in sync with the four staff report outcomes.
   DEFERRED records a request for the Manager to arrange a later shift. */
USE [ElderCareDB_V3_Simple];
GO

SET NOCOUNT ON;
SET XACT_ABORT ON;

DECLARE @careTasksId int = OBJECT_ID(N'dbo.CareTasks', N'U');
IF @careTasksId IS NULL
BEGIN
    RAISERROR(N'dbo.CareTasks was not found in the current database.', 16, 1);
    RETURN;
END;

IF EXISTS (
    SELECT 1
    FROM sys.check_constraints
    WHERE parent_object_id = @careTasksId
      AND name = N'CK_CareTasks_Status'
      AND definition LIKE N'%PENDING%'
      AND definition LIKE N'%IN_PROGRESS%'
      AND definition LIKE N'%COMPLETED%'
      AND definition LIKE N'%NOT_COMPLETED%'
      AND definition LIKE N'%DEFERRED%'
      AND definition LIKE N'%CANCELLED%'
      AND NOT EXISTS (
          SELECT 1
          FROM sys.check_constraints otherCheck
          WHERE otherCheck.parent_object_id = @careTasksId
            AND otherCheck.name <> N'CK_CareTasks_Status'
            AND (
                (otherCheck.parent_column_id = COLUMNPROPERTY(@careTasksId, N'Status', 'ColumnId')
                 OR (otherCheck.definition LIKE N'%Status%'
                     AND otherCheck.definition NOT LIKE N'%DiaryStatus%'))
                AND (otherCheck.definition LIKE N'%NOT_COMPLETED%'
                     OR (otherCheck.definition LIKE N'%PENDING%'
                         AND otherCheck.definition LIKE N'%IN_PROGRESS%'
                         AND otherCheck.definition LIKE N'%COMPLETED%'))
            )
      )
)
BEGIN
    PRINT N'CareTasks status constraint already allows all report outcomes.';
    RETURN;
END;

BEGIN TRANSACTION;

DECLARE @constraintName sysname;
DECLARE @dropConstraint nvarchar(max);
DECLARE careTaskStatusChecks CURSOR LOCAL FAST_FORWARD FOR
    SELECT name
    FROM sys.check_constraints
    WHERE parent_object_id = @careTasksId
      AND (
            name = N'CK_CareTasks_Status'
            OR (
                (parent_column_id = COLUMNPROPERTY(@careTasksId, N'Status', 'ColumnId')
                 OR (definition LIKE N'%Status%' AND definition NOT LIKE N'%DiaryStatus%'))
                AND (definition LIKE N'%NOT_COMPLETED%'
                     OR definition LIKE N'%DEFERRED%'
                     OR (definition LIKE N'%PENDING%'
                         AND definition LIKE N'%IN_PROGRESS%'
                         AND definition LIKE N'%COMPLETED%'))
            )
      );

OPEN careTaskStatusChecks;
FETCH NEXT FROM careTaskStatusChecks INTO @constraintName;
WHILE @@FETCH_STATUS = 0
BEGIN
    SET @dropConstraint = N'ALTER TABLE dbo.CareTasks DROP CONSTRAINT ' + QUOTENAME(@constraintName) + N';';
    EXEC sys.sp_executesql @dropConstraint;
    FETCH NEXT FROM careTaskStatusChecks INTO @constraintName;
END;
CLOSE careTaskStatusChecks;
DEALLOCATE careTaskStatusChecks;

ALTER TABLE dbo.CareTasks WITH CHECK
    ADD CONSTRAINT CK_CareTasks_Status
        CHECK (Status IN ('PENDING', 'IN_PROGRESS', 'COMPLETED', 'NOT_COMPLETED', 'DEFERRED', 'CANCELLED'));

COMMIT TRANSACTION;
PRINT N'CareTasks status constraint updated for the four staff report outcomes.';
