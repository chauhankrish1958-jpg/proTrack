-- Migration V1: Expand profile_picture column to MEDIUMTEXT
-- Accommodates up to 16MB (used with server-side validation <= 200KB)
ALTER TABLE users MODIFY COLUMN profile_picture MEDIUMTEXT DEFAULT NULL;
