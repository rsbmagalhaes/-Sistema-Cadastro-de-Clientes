-- Esquema inferido dos DAOs (nao havia script original no repositorio).
CREATE DATABASE IF NOT EXISTS curso_devmedia CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;
USE curso_devmedia;

CREATE TABLE IF NOT EXISTS tb_uf (
  id_uf     INT PRIMARY KEY AUTO_INCREMENT,
  sigla     CHAR(2)      NOT NULL,
  descricao VARCHAR(50)  NOT NULL
);

CREATE TABLE IF NOT EXISTS tb_endereco (
  id_endereco INT PRIMARY KEY AUTO_INCREMENT,
  logadouro   VARCHAR(100) NOT NULL,
  bairro      VARCHAR(60)  NOT NULL,
  cidade      VARCHAR(60)  NOT NULL,
  numero      BIGINT       NOT NULL,
  cep         INT          NOT NULL,
  cod_uf      INT          NOT NULL,
  FOREIGN KEY (cod_uf) REFERENCES tb_uf (id_uf)
);

CREATE TABLE IF NOT EXISTS tb_pessoa (
  id_pessoa    INT PRIMARY KEY AUTO_INCREMENT,
  nome         VARCHAR(100) NOT NULL,
  cpf          BIGINT       NOT NULL,
  sexo         CHAR(1)      NOT NULL,
  dt_nasc      DATE         NOT NULL,
  cod_endereco INT          NULL,
  FOREIGN KEY (cod_endereco) REFERENCES tb_endereco (id_endereco)
);

-- senha ja com tamanho para hash (VARCHAR(255)), como MigrarSenhas deixaria.
CREATE TABLE IF NOT EXISTS tb_login (
  id    INT PRIMARY KEY AUTO_INCREMENT,
  nome  VARCHAR(50)  NOT NULL,
  senha VARCHAR(255) NOT NULL
);

INSERT INTO tb_uf (sigla, descricao) VALUES
('AC','Acre'),('AL','Alagoas'),('AP','Amapá'),('AM','Amazonas'),('BA','Bahia'),
('CE','Ceará'),('DF','Distrito Federal'),('ES','Espírito Santo'),('GO','Goiás'),
('MA','Maranhão'),('MT','Mato Grosso'),('MS','Mato Grosso do Sul'),('MG','Minas Gerais'),
('PA','Pará'),('PB','Paraíba'),('PR','Paraná'),('PE','Pernambuco'),('PI','Piauí'),
('RJ','Rio de Janeiro'),('RN','Rio Grande do Norte'),('RS','Rio Grande do Sul'),
('RO','Rondônia'),('RR','Roraima'),('SC','Santa Catarina'),('SP','São Paulo'),
('SE','Sergipe'),('TO','Tocantins');
