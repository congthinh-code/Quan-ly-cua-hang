-- Creates PackagedFoodStoreDB for a NEW environment.
-- Safe to run again: an existing database is never changed or deleted.
-- Requires SQL Server 2019 or later (UTF-8 collation).

IF DB_ID(N'PackagedFoodStoreDB') IS NOT NULL
    PRINT 'PackagedFoodStoreDB already exists. Nothing was changed.';
ELSE IF CAST(SERVERPROPERTY('ProductMajorVersion') AS int) < 15
    PRINT 'SQL Server 2019 or later is required. Nothing was created.';
ELSE
BEGIN
    EXEC (N'CREATE DATABASE PackagedFoodStoreDB
            COLLATE Vietnamese_100_CI_AS_SC_UTF8');
    PRINT 'PackagedFoodStoreDB was created.';
END
GO

SELECT name, collation_name
FROM sys.databases
WHERE name = N'PackagedFoodStoreDB';
GO