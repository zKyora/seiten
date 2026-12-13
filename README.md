# Torii

(Antes se chamava Seiten; o pacote interno continua `dev.kyora.seiten` para não perder a instalação.)

Leitor de mangá e manhwa para Android, de uso pessoal. Funciona sozinho no celular, com as extensões do Mihon, sem servidor.

Baseado no [Mihon](https://github.com/mihonapp/mihon) 0.21.3, que é software livre sob a licença Apache 2.0 (ver `LICENSE`). O Torii não é afiliado ao projeto Mihon.

## Como sai o APK

Cada envio para a `main` faz o GitHub:

1. compilar o app (APKs de todas as arquiteturas);
2. abrir a versão x86_64 num Android virtual e conferir que ela abre e navega sem erro;
3. publicar `Torii-N.apk` (arm64, para o celular) na página de versões.

A chave de assinatura fica nos segredos do repositório (`SEITEN_KEYSTORE`, `SEITEN_KEYSTORE_PASSWORD`), nunca no código. Sempre a mesma chave, para cada versão instalar por cima da anterior.

## Diferenças em relação ao Mihon

- Pacote `dev.kyora.seiten`, nome e ícone próprios; instala ao lado do Mihon.
- Sem telemetria e sem o atualizador do Mihon.
