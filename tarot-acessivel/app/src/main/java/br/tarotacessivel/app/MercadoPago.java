package br.tarotacessivel.app;

import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Cobrança automática pelo Mercado Pago (versão 1.17). A página pede, o Java conversa com a API (o navegador da
 * WebView não pode, por CORS). Só fala com api.mercadopago.com, e o token de acesso é o de quem atende, guardado
 * só no celular. Usado para: criar um link de pagamento (Checkout Pro, POST /checkout/preferences), procurar se
 * já pagou (GET /v1/payments/search?external_reference=...) e testar o token (GET /users/me).
 * Resposta: window.mpResposta(pedido, status, texto).
 */
class MercadoPago {
    private static final ExecutorService fila = Executors.newFixedThreadPool(2);

    static void pedir(MainActivity tela, String pedido, String metodo, String caminho, String corpo, String token) {
        fila.execute(() -> {
            int status = 0;
            String texto;
            try {
                if (caminho == null || !caminho.matches("/(checkout/preferences|v1/payments/search\\?[A-Za-z0-9_=&.%-]{1,300}|users/me)"))
                    throw new Exception("caminho não permitido");
                if (!"GET".equals(metodo) && !"POST".equals(metodo)) throw new Exception("método não permitido");
                if (token == null || token.trim().isEmpty()) throw new Exception("falta o token do Mercado Pago nos Ajustes");
                HttpURLConnection c = (HttpURLConnection) new URL("https://api.mercadopago.com" + caminho).openConnection();
                c.setConnectTimeout(15000);
                c.setReadTimeout(20000);
                c.setRequestMethod(metodo);
                c.setRequestProperty("Authorization", "Bearer " + token.trim());
                c.setRequestProperty("Accept", "application/json");
                if ("POST".equals(metodo)) {
                    byte[] b = (corpo == null ? "{}" : corpo).getBytes(StandardCharsets.UTF_8);
                    c.setDoOutput(true);
                    c.setRequestProperty("Content-Type", "application/json");
                    c.setRequestProperty("X-Idempotency-Key", pedido);
                    try (OutputStream o = c.getOutputStream()) { o.write(b); }
                }
                status = c.getResponseCode();
                InputStream in = status >= 400 ? c.getErrorStream() : c.getInputStream();
                ByteArrayOutputStream out = new ByteArrayOutputStream();
                if (in != null) try (InputStream i = in) {
                    byte[] buf = new byte[8192];
                    int n;
                    while ((n = i.read(buf)) > 0) { out.write(buf, 0, n); if (out.size() > 2_000_000) break; }
                }
                c.disconnect();
                texto = out.toString("UTF-8");
            } catch (java.net.UnknownHostException e) {
                texto = "sem internet";
            } catch (Exception e) {
                texto = String.valueOf(e.getMessage());
            }
            tela.js("window.mpResposta && window.mpResposta(" + JSONObject.quote(pedido) + "," + status + "," + JSONObject.quote(texto) + ")");
        });
    }
}
