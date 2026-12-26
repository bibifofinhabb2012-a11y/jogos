package br.pocodebolso.app;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Tampa dados pessoais antes de um relatório sair do celular. Não garante tudo: por isso a pessoa vê a prévia. Não usa Android. */
final class Mascara {
    private Mascara() {}
    static int trocas;

    private static String trocar(String t, String regex, String por) {
        Matcher m = Pattern.compile(regex).matcher(t);
        StringBuffer sb = new StringBuffer();
        while (m.find()) { trocas++; m.appendReplacement(sb, por); }
        return m.appendTail(sb).toString();
    }

    static synchronized String limpar(String t) {
        trocas = 0;
        t = trocar(t, "(https?://[^\\s\"']*?/mcp/)[A-Za-z0-9_-]{8,}", "$1[chave]");
        t = trocar(t, "(?i)(authorization\"?\\s*[:=]\\s*\"?(?:bearer|basic)\\s+)[^\\s\",]+", "$1[segredo]");
        t = trocar(t, "(?i)\\b((?:[\\w-]*(?:senha|password|passwd|secret|token|api_?key|apikey|cookie|session_?id|auth_?key|private_?key))\"?\\s*[:=]\\s*\"?)(?!\\[|null\\b|true\\b|false\\b|\\d\\b)[^\\s\",;&}]{3,}", "$1[segredo]");
        t = trocar(t, "\\b(?:sk-[\\w-]{16,}|gh[pousr]_\\w{20,}|github_pat_\\w{20,}|AIza[\\w-]{30,}|xox[abp]-[\\w-]{10,}|eyJ[\\w-]{10,}\\.[\\w-]{10,}\\.[\\w-]*)", "[segredo]");
        t = trocar(t, "\\b\\d{8,15}(?:-\\d+)?@(?:s\\.whatsapp\\.net|c\\.us|g\\.us|lid|broadcast)", "[contato do WhatsApp]");
        t = trocar(t, "[\\w.+-]+@[\\w-]+(?:\\.[\\w-]+)*\\.[a-zA-Z]{2,}\\b", "[e-mail]");
        t = trocar(t, "\\b\\d{3}\\.\\d{3}\\.\\d{3}-\\d{2}\\b", "[CPF]");
        t = trocar(t, "\\b\\d{2}\\.\\d{3}\\.\\d{3}/\\d{4}-\\d{2}\\b", "[CNPJ]");
        t = trocar(t, "\\b(?:\\d{4}[ -]){3}\\d{4}\\b", "[cartão]");
        t = trocar(t, "(?<![\\w.])\\+\\d{1,3}[\\s-]?\\(?\\d{2,3}\\)?[\\s-]?\\d{4,5}[\\s-]?\\d{4}(?!\\w)", "[telefone]");
        t = trocar(t, "\\(\\d{2}\\)\\s?\\d{4,5}[\\s-]?\\d{4}\\b", "[telefone]");
        t = trocar(t, "\\b(?:55)?[1-9]{2}9\\d{8}\\b", "[telefone]");
        t = trocar(t, "(?i)\\b((?:c[óo]digo|code|otp|pin)\\b[^\\d\\n]{0,24})\\d{4,8}\\b", "$1[código]");
        t = trocar(t, "\\b(?:[0-9A-Fa-f]{2}:){5}[0-9A-Fa-f]{2}\\b", "[endereço de rede]");
        t = trocar(t, "(?i)((?:serialno|imei\\d?|meid|iccid|imsi|android_id|advertising_id|bluetooth_name|bluetooth_address|device_name|gsf_?id)\\]?\"?\\s*[:=]\\s*\\[?\"?)[^\\s\\],\"]+", "$1[identificador]");
        t = trocar(t, "(?i)(\\bSSID\"?\\s*[:=]\\s*)(?:\"[^\"\\n]*\"|[^\\s,]+)", "$1[rede Wi-Fi]");
        t = trocar(t, "\\b[0-9a-fA-F]{48,}\\b", "[chave longa]");
        return t;
    }
}
