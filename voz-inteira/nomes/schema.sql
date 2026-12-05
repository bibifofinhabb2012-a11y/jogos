-- servidor de nomes do Voz Inteira (Cloudflare D1). Pode rodar de novo: só cria o que falta.
CREATE TABLE IF NOT EXISTS nomes (
  nome TEXT PRIMARY KEY,          -- como a pessoa escolheu, já normalizado (minúsculas, sem acento)
  esqueleto TEXT NOT NULL UNIQUE, -- sem pontos e com 0→o, 1 e i→l...: impede nomes que imitam outros
  exibir TEXT NOT NULL,           -- o nome que aparece (o "Meu nome" do app)
  id TEXT NOT NULL,               -- canal no ntfy
  pk TEXT NOT NULL,               -- chave pública da conversa (ECDH P-256)
  sk TEXT NOT NULL,               -- chave pública de assinatura (ECDSA P-256): quem é dono do nome
  criado INTEGER NOT NULL,
  atualizado INTEGER NOT NULL,
  apagado INTEGER                 -- quando foi largado; fica reservado ao dono por 30 dias
);
CREATE INDEX IF NOT EXISTS nomes_sk ON nomes(sk);
CREATE TABLE IF NOT EXISTS limites (chave TEXT PRIMARY KEY, n INTEGER NOT NULL, ate INTEGER NOT NULL);
