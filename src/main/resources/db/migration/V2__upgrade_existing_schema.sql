-- Flyway'den once ddl-auto ile olusmus veritabanlarini guncel semaya tasir.
-- V1 tablolari "IF NOT EXISTS" ile olusturdugu icin eski tablolara yeni sutunlar eklenmez;
-- bu goc eksik sutunlari yalnizca yoksa ekler (temiz kurulumda hicbir sey yapmaz).

SET @s = (SELECT IF(COUNT(*) = 0,
    'ALTER TABLE analysis_result ADD COLUMN source_code_snapshot TEXT',
    'SELECT 1')
  FROM information_schema.columns
  WHERE table_schema = DATABASE() AND table_name = 'analysis_result' AND column_name = 'source_code_snapshot');
PREPARE stmt FROM @s;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;
