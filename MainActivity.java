package com.booster;

import android.app.Activity;
import android.app.ActivityManager;
import android.app.AlertDialog;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.BatteryManager;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.util.DisplayMetrics;
import android.view.Display;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import rikka.shizuku.Shizuku;

public class MainActivity extends Activity {
    private static final int FUNDO = Color.parseColor("#0B1118");
    private static final int CARTAO = Color.parseColor("#16212E");
    private static final int DESTAQUE = Color.parseColor("#22D3A6");
    private static final int CINZA = Color.parseColor("#8FA3B8");
    private static final String[] NOMES = {"Normal (100%)", "Médio (90%)", "Baixo (80%)", "Muito baixo (70%)"};
    private static final int[] ESCALAS = {100, 90, 80, 70};
    private static final String[] NOMES_DPI = {"DPI automático", "DPI 10% menor", "DPI 20% menor"};
    private static final int[] DPIS = {100, 90, 80};

    private final Handler espera = new Handler();
    private SharedPreferences dados;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        dados = getPreferences(MODE_PRIVATE);
    }

    // voltou do jogo: conta o tempo e restaura a resolução
    @Override
    protected void onStart() {
        super.onStart();
        long inicio = dados.getLong("inicio", 0);
        if (inicio > 0) {
            long passou = Math.min(System.currentTimeMillis() - inicio, 6 * 3600000L);
            dados.edit().putLong("tempo", dados.getLong("tempo", 0) + passou)
                    .putLong("inicio", 0).apply();
        }
        if (dados.getBoolean("reduzido", false) && Shizuku.pingBinder()
                && Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED) {
            restaurar();
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        montar();
    }

    // ---------- tela principal ----------

    private void montar() {
        LinearLayout tela = new LinearLayout(this);
        tela.setOrientation(LinearLayout.VERTICAL);
        tela.setPadding(dp(16), dp(20), dp(16), dp(20));

        tela.addView(texto("MEU BOOSTER", 22, DESTAQUE, true));

        Intent bateria = registerReceiver(null, new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
        int nivel = 0;
        float calor = 0;
        if (bateria != null) {
            nivel = bateria.getIntExtra(BatteryManager.EXTRA_LEVEL, 0) * 100
                    / Math.max(1, bateria.getIntExtra(BatteryManager.EXTRA_SCALE, 100));
            calor = bateria.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 0) / 10f;
        }
        ActivityManager.MemoryInfo memoria = memoria();
        int hz = Math.round(getWindowManager().getDefaultDisplay().getRefreshRate());

        LinearLayout celular = cartao(tela);
        celular.addView(texto(Build.MANUFACTURER + " " + Build.MODEL, 20, Color.WHITE, true));
        celular.addView(texto("Android " + Build.VERSION.RELEASE + " · "
                + (memoria.totalMem / (1024 * 1024)) + " MB de RAM", 13, CINZA, false));
        LinearLayout linha = linha(celular);
        numero(linha, nivel + "%", "Bateria");
        numero(linha, Math.round(calor) + "°C", "Calor");
        numero(linha, (memoria.availMem / (1024 * 1024)) + " MB", "RAM livre");
        numero(linha, hz + " Hz", "Tela");

        Set<String> jogos = jogos();
        LinearLayout resumo = linha(cartao(tela));
        numero(resumo, String.valueOf(jogos.size()), "Jogos");
        numero(resumo, String.valueOf(dados.getInt("sessoes", 0)), "Sessões");
        numero(resumo, (dados.getLong("tempo", 0) / 60000) + " min", "Jogado");

        String dica = "Tudo certo para jogar.";
        if (calor >= 40) dica = "Celular quente. Espere esfriar antes de jogar.";
        else if (nivel <= 20) dica = "Bateria baixa. O celular pode reduzir o desempenho.";
        else if (memoria.lowMemory) dica = "Pouca memória. Toque em LIMPAR RAM.";
        cartao(tela).addView(texto("Dica: " + dica, 14, Color.WHITE, false));

        botao(tela, "LIMPAR RAM", () -> limpar(null));
        botao(tela, "RESOLUÇÃO NORMAL", () -> {
            if (shizukuPronto()) restaurar();
        });

        tela.addView(texto("\nGAME TUNER", 16, DESTAQUE, true));
        for (String pacote : jogos) {
            String nome = nome(pacote);
            if (nome == null) continue;
            int escala = dados.getInt("escala_" + pacote, 100);
            View item = botao(tela, nome + "  ·  " + escala + "%", () -> ajustar(nome, pacote));
            item.setOnLongClickListener(v -> {
                remover(nome, pacote);
                return true;
            });
        }
        botao(tela, "+ ADICIONAR JOGO", this::adicionar);
        tela.addView(texto("Segure o dedo no jogo para remover.", 12, CINZA, false));

        ScrollView rolagem = new ScrollView(this);
        rolagem.setBackgroundColor(FUNDO);
        rolagem.addView(tela);
        setContentView(rolagem);
    }

    // ---------- peças visuais ----------

    private int dp(int v) {
        return Math.round(v * getResources().getDisplayMetrics().density);
    }

    private TextView texto(String s, int tamanho, int cor, boolean negrito) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(tamanho);
        t.setTextColor(cor);
        if (negrito) t.setTypeface(Typeface.DEFAULT_BOLD);
        return t;
    }

    private GradientDrawable fundo(int cor) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(cor);
        g.setCornerRadius(dp(16));
        return g;
    }

    private void espacar(View v) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        p.topMargin = dp(10);
        v.setLayoutParams(p);
    }

    private LinearLayout cartao(LinearLayout pai) {
        LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.VERTICAL);
        c.setPadding(dp(16), dp(16), dp(16), dp(16));
        c.setBackground(fundo(CARTAO));
        espacar(c);
        pai.addView(c);
        return c;
    }

    private LinearLayout linha(LinearLayout pai) {
        LinearLayout l = new LinearLayout(this);
        l.setPadding(0, dp(8), 0, 0);
        pai.addView(l);
        return l;
    }

    private void numero(LinearLayout linha, String valor, String legenda) {
        LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.VERTICAL);
        c.addView(texto(valor, 15, Color.WHITE, true));
        c.addView(texto(legenda, 11, CINZA, false));
        c.setLayoutParams(new LinearLayout.LayoutParams(0,
                LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        linha.addView(c);
    }

    private View botao(LinearLayout pai, String s, Runnable acao) {
        TextView b = texto(s, 15, Color.WHITE, true);
        b.setGravity(Gravity.CENTER);
        b.setPadding(dp(12), dp(14), dp(12), dp(14));
        b.setBackground(fundo(CARTAO));
        b.setOnClickListener(v -> acao.run());
        espacar(b);
        pai.addView(b);
        return b;
    }

    // ---------- jogos ----------

    private Set<String> jogos() {
        return new HashSet<>(dados.getStringSet("jogos", new HashSet<>()));
    }

    private String nome(String pacote) {
        PackageManager pm = getPackageManager();
        try {
            return pm.getApplicationLabel(pm.getApplicationInfo(pacote, 0)).toString();
        } catch (PackageManager.NameNotFoundException e) {
            return null;
        }
    }

    private List<ResolveInfo> apps() {
        Intent i = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER);
        return getPackageManager().queryIntentActivities(i, 0);
    }

    private void adicionar() {
        PackageManager pm = getPackageManager();
        List<ResolveInfo> lista = apps();
        Collections.sort(lista, new ResolveInfo.DisplayNameComparator(pm));
        List<String> nomes = new ArrayList<>();
        List<String> pacotes = new ArrayList<>();
        for (ResolveInfo app : lista) {
            if (app.activityInfo.packageName.equals(getPackageName())) continue;
            nomes.add(app.loadLabel(pm).toString());
            pacotes.add(app.activityInfo.packageName);
        }
        new AlertDialog.Builder(this)
                .setTitle("Escolha o jogo")
                .setItems(nomes.toArray(new String[0]), (d, i) -> {
                    Set<String> jogos = jogos();
                    jogos.add(pacotes.get(i));
                    dados.edit().putStringSet("jogos", jogos).apply();
                    montar();
                })
                .show();
    }

    private void remover(String nome, String pacote) {
        new AlertDialog.Builder(this)
                .setTitle("Remover " + nome + "?")
                .setPositiveButton("Remover", (d, w) -> {
                    Set<String> jogos = jogos();
                    jogos.remove(pacote);
                    dados.edit().putStringSet("jogos", jogos).apply();
                    montar();
                })
                .setNegativeButton("Cancelar", null)
                .show();
    }

    // ajuste salvo para cada jogo
    private void ajustar(String nome, String jogo) {
        int salvo = dados.getInt("escala_" + jogo, 100);
        int[] escolha = {0};
        for (int i = 0; i < ESCALAS.length; i++) {
            if (ESCALAS[i] == salvo) escolha[0] = i;
        }
        new AlertDialog.Builder(this)
                .setTitle(nome + " · resolução")
                .setSingleChoiceItems(NOMES, escolha[0], (d, i) -> escolha[0] = i)
                .setPositiveButton("PRÓXIMO", (d, w) -> {
                    dados.edit().putInt("escala_" + jogo, ESCALAS[escolha[0]]).apply();
                    ajustarDpi(nome, ESCALAS[escolha[0]], jogo);
                })
                .setNegativeButton("Cancelar", null)
                .show();
    }

    private void ajustarDpi(String nome, int escala, String jogo) {
        int salvo = dados.getInt("dpi_" + jogo, 100);
        int[] escolha = {0};
        for (int i = 0; i < DPIS.length; i++) {
            if (DPIS[i] == salvo) escolha[0] = i;
        }
        new AlertDialog.Builder(this)
                .setTitle(nome + " · DPI")
                .setSingleChoiceItems(NOMES_DPI, escolha[0], (d, i) -> escolha[0] = i)
                .setPositiveButton("JOGAR", (d, w) -> {
                    dados.edit().putInt("dpi_" + jogo, DPIS[escolha[0]]).apply();
                    aplicar(escala, DPIS[escolha[0]], jogo);
                })
                .setNegativeButton("Cancelar", null)
                .show();
    }

    private void aplicar(int escala, int dpi, String jogo) {
        if (escala < 100 || dpi < 100) {
            if (!shizukuPronto()) return;
            Display.Mode modo = getWindowManager().getDefaultDisplay().getMode();
            int largura = modo.getPhysicalWidth() * escala / 100;
            int altura = modo.getPhysicalHeight() * escala / 100;
            int densidade = DisplayMetrics.DENSITY_DEVICE_STABLE * escala / 100 * dpi / 100;
            dados.edit().putBoolean("reduzido", true).commit();
            if (!comando("wm size " + largura + "x" + altura + " && wm density " + densidade)) {
                restaurar();
                avisar("Não consegui mudar a resolução.");
                return;
            }
        }
        limpar(jogo);
    }

    // ---------- limpeza e Shizuku ----------

    private ActivityManager.MemoryInfo memoria() {
        ActivityManager.MemoryInfo m = new ActivityManager.MemoryInfo();
        getSystemService(ActivityManager.class).getMemoryInfo(m);
        return m;
    }

    private void limpar(String jogo) {
        long antes = memoria().availMem / (1024 * 1024);
        ActivityManager am = getSystemService(ActivityManager.class);
        for (ResolveInfo app : apps()) {
            String p = app.activityInfo.packageName;
            if (p.equals(getPackageName()) || p.equals(jogo)
                    || p.startsWith("moe.shizuku")) continue;
            am.killBackgroundProcesses(p);
        }
        espera.postDelayed(() -> {
            avisar("RAM livre: " + antes + " -> " + (memoria().availMem / (1024 * 1024)) + " MB");
            if (jogo == null) {
                montar();
                return;
            }
            Intent abrir = getPackageManager().getLaunchIntentForPackage(jogo);
            if (abrir != null) {
                dados.edit().putInt("sessoes", dados.getInt("sessoes", 0) + 1)
                        .putLong("inicio", System.currentTimeMillis()).apply();
                startActivity(abrir);
            }
        }, 1000);
    }

    private void restaurar() {
        if (comando("wm size reset && wm density reset")) {
            dados.edit().putBoolean("reduzido", false).apply();
        }
    }

    private boolean shizukuPronto() {
        if (!Shizuku.pingBinder()) {
            avisar("Abra o Shizuku e inicie o serviço.");
            return false;
        }
        if (Shizuku.checkSelfPermission() != PackageManager.PERMISSION_GRANTED) {
            Shizuku.requestPermission(1);
            avisar("Permita o acesso e toque de novo.");
            return false;
        }
        return true;
    }

    private boolean comando(String texto) {
        try {
            java.lang.reflect.Method m = Shizuku.class.getDeclaredMethod(
                    "newProcess", String[].class, String[].class, String.class);
            m.setAccessible(true);
            Process p = (Process) m.invoke(null, new String[]{"sh", "-c", texto}, null, null);
            return p.waitFor() == 0;
        } catch (Exception e) {
            return false;
        }
    }

    private void avisar(String s) {
        Toast.makeText(this, s, Toast.LENGTH_LONG).show();
    }
}
