-- Uygulamanın kullandığı MySQL kullanıcısını oluşturur (root ile BİR KEZ çalıştırılır).
-- Çalıştırma: mysql -u root -p < sql/01-create-user.sql

CREATE USER IF NOT EXISTS 'springstudent'@'localhost' IDENTIFIED BY 'springstudent';

GRANT SELECT, INSERT, UPDATE, DELETE, CREATE, ALTER, INDEX, REFERENCES ON refactorlab.* TO 'springstudent'@'localhost';

FLUSH PRIVILEGES;
