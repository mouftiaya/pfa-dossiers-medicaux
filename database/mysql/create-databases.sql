-- Creates the 7 databases of the application (utf8mb4, so accents and symbols such as « » ≤ µ are stored correctly).
-- phpMyAdmin: open the "SQL" tab, paste this script, click "Go" (Exécuter).
-- Command line: mysql -u root -p < database/mysql/create-databases.sql
-- The tables are created automatically by the services at their first start (Hibernate ddl-auto: update).
CREATE DATABASE IF NOT EXISTS authdb         CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;
CREATE DATABASE IF NOT EXISTS patientdb      CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;
CREATE DATABASE IF NOT EXISTS consultationdb CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;
CREATE DATABASE IF NOT EXISTS resultsdb      CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;
CREATE DATABASE IF NOT EXISTS aidb           CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;
CREATE DATABASE IF NOT EXISTS glucosedb      CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;
CREATE DATABASE IF NOT EXISTS notificationdb CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;
