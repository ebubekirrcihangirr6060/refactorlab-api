-- NOT: Veritabanı şeması için tek kaynak (source of truth) Flyway'dir (src/main/resources/db/migration).
-- Bu dosya yalnızca yerel MySQL'de el ile kullanıcı oluşturmak isteyenler için referans olarak tutulur.
-- Uygulamanın kullandığı MySQL kullanıcısını oluşturur (root ile BİR KEZ çalıştırılır).
-- Çalıştırma: mysql -u root -p < sql/01-create-user.sql

CREATE USER IF NOT EXISTS 'springstudent'@'localhost' IDENTIFIED BY 'springstudent';

GRANT SELECT, INSERT, UPDATE, DELETE, CREATE, ALTER, INDEX, REFERENCES ON refactorlab.* TO 'springstudent'@'localhost';

FLUSH PRIVILEGES;
