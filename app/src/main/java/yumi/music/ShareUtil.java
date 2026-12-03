package yumi.music;

import android.app.Activity;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Shader;
import android.net.Uri;
import android.widget.Toast;

import java.io.File;
import java.io.FileOutputStream;

import yumi.music.model.Song;

/**
 * v435：站外分享。没有接微信 SDK（需要 AppID / 审核），因此：
 * 1) 文本 / 链接走系统 ACTION_SEND，可直接选微信、QQ、微博；
 * 2) 微信状态不是第三方分享目标，改为生成 1080x1920 状态图，再交给微信；
 * 3) 所有图片走 ShareProvider，避免 Android 7 的 file:// 崩溃。
 */
public class ShareUtil {

    /**
     * v436：站外分享统一落到 APK 安装包直链，不再是 SPlayer 网页落地页。
     * 每次发版上传新包后更新这个常量，并在发版前用 curl 验证 200。
     */
    public static final String DOWNLOAD_URL = "https://aka.doubaocdn.com/s/TZrIbnzCp3";
    public static final String HOME = DOWNLOAD_URL;

    public static String downloadUrl() {
        return DOWNLOAD_URL;
    }
    private static final int ACCENT = 0xFF2E8BFF;

    public static String songText(Song s) {
        if (s == null) return "我在用 YUMI 听歌 " + HOME;
        String name = s.name == null ? "这首歌" : s.name;
        String artist = s.artist == null ? "" : s.artist;
        return "我在 YUMI 听到《" + name + "》"
                + (artist.length() > 0 ? " - " + artist : "")
                + "，一起听：" + HOME;
    }

    public static void copy(Activity a, Song s) {
        try {
            ClipboardManager cm = (ClipboardManager) a.getSystemService(Context.CLIPBOARD_SERVICE);
            cm.setPrimaryClip(ClipData.newPlainText("YUMI 分享", songText(s)));
            Toast.makeText(a, "文案与链接已复制", Toast.LENGTH_SHORT).show();
        } catch (Throwable t) {
            Toast.makeText(a, "复制失败", Toast.LENGTH_SHORT).show();
        }
    }

    /** 系统分享面板：微信、QQ、微博等已安装应用都会出现。 */
    public static void system(Activity a, Song s) {
        try {
            Intent i = new Intent(Intent.ACTION_SEND);
            i.setType("text/plain");
            i.putExtra(Intent.EXTRA_SUBJECT, s == null ? "YUMI 音乐" : s.name);
            i.putExtra(Intent.EXTRA_TEXT, songText(s));
            a.startActivity(Intent.createChooser(i, "分享到"));
        } catch (Throwable t) {
            Toast.makeText(a, "没有可用的分享应用", Toast.LENGTH_SHORT).show();
        }
    }

    /** 定向唤起微信/QQ；没有安装时回退系统分享。 */
    public static void toPackage(Activity a, Song s, String pkg, String label) {
        try {
            Intent i = new Intent(Intent.ACTION_SEND);
            i.setType("text/plain");
            i.putExtra(Intent.EXTRA_TEXT, songText(s));
            if (pkg != null && pkg.length() > 0) i.setPackage(pkg);
            a.startActivity(i);
            Toast.makeText(a, "已打开" + label + "，选择聊天或朋友圈发送", Toast.LENGTH_SHORT).show();
        } catch (Throwable t) {
            system(a, s);
        }
    }

    /** 微信状态：生成 9:16 图，再交给微信（状态需用户在微信里手动发布）。 */
    public static void wechatStatus(final Activity a, final Song s) {
        new Thread(new Runnable() {
            public void run() {
                final File f = buildStatusImage(a, s);
                a.runOnUiThread(new Runnable() {
                    public void run() {
                        if (f == null) {
                            Toast.makeText(a, "状态图生成失败", Toast.LENGTH_SHORT).show();
                            return;
                        }
                        boolean ok = sendImage(a, f, "com.tencent.mm", "微信状态图已生成，选择微信后到「状态」发布", s);
                        if (!ok) Toast.makeText(a, "状态图已生成，请用系统分享保存到相册", Toast.LENGTH_LONG).show();
                    }
                });
            }
        }).start();
    }

    /** 朋友圈/聊天图片分享，统一走 9:16 海报。 */
    public static void posterTo(final Activity a, final Song s, final String pkg, final String label) {
        new Thread(new Runnable() {
            public void run() {
                final File f = buildStatusImage(a, s);
                a.runOnUiThread(new Runnable() {
                    public void run() {
                        if (f == null) {
                            Toast.makeText(a, "分享图生成失败", Toast.LENGTH_SHORT).show();
                            return;
                        }
                        sendImage(a, f, pkg, label + " · 选择图片发送", s);
                    }
                });
            }
        }).start();
    }

    private static boolean sendImage(Activity a, File f, String pkg, String tip, Song s) {
        try {
            Uri uri = ShareProvider.uriFor(f);
            Intent i = new Intent(Intent.ACTION_SEND);
            i.setType("image/png");
            i.putExtra(Intent.EXTRA_STREAM, uri);
            i.putExtra(Intent.EXTRA_TEXT, songText(s));
            i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            if (pkg != null && pkg.length() > 0) {
                i.setPackage(pkg);
                try {
                    a.grantUriPermission(pkg, uri, Intent.FLAG_GRANT_READ_URI_PERMISSION);
                } catch (Throwable ignored) { }
            }
            a.startActivity(i);
            Toast.makeText(a, tip, Toast.LENGTH_SHORT).show();
            return true;
        } catch (Throwable t) {
            try {
                Intent i = new Intent(Intent.ACTION_SEND);
                i.setType("image/png");
                i.putExtra(Intent.EXTRA_STREAM, ShareProvider.uriFor(f));
                i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
                a.startActivity(Intent.createChooser(i, "分享图片"));
                return true;
            } catch (Throwable t2) {
                return false;
            }
        }
    }

    public static File buildStatusImage(Context c, Song s) {
        try {
            int w = 1080, h = 1920;
            Bitmap bm = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
            Canvas cv = new Canvas(bm);
            Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
            LinearGradient bg = new LinearGradient(0, 0, w, h,
                    new int[]{0xFF07111F, 0xFF0C2035, 0xFF102A46},
                    null, Shader.TileMode.CLAMP);
            p.setShader(bg);
            cv.drawRect(0, 0, w, h, p);

            p.setShader(null);
            p.setColor(0x332E8BFF);
            cv.drawCircle(w * 0.82f, h * 0.16f, 260, p);
            p.setColor(0x22FFFFFF);
            cv.drawCircle(w * 0.16f, h * 0.82f, 240, p);

            p.setColor(0xFFEAF2FF);
            p.setTextSize(42);
            p.setFakeBoldText(true);
            cv.drawText("YUMI MUSIC", 72, 110, p);
            p.setTextSize(26);
            p.setColor(0x99D8E6F8);
            p.setFakeBoldText(false);
            cv.drawText("把喜欢的歌，放进今天的情绪里", 72, 158, p);

            int art = 720;
            int left = (w - art) / 2;
            int top = 300;
            Bitmap cover = s == null ? null : CoverCache.get(s.picUrl);
            RectF rf = new RectF(left, top, left + art, top + art);
            if (cover != null) {
                cv.drawBitmap(cover, null, rf, null);
            } else {
                p.setShader(new LinearGradient(left, top, left + art, top + art,
                        new int[]{0xFF1B3A5C, 0xFF2E8BFF, 0xFF7BC8FF},
                        null, Shader.TileMode.CLAMP));
                cv.drawRoundRect(rf, 36, 36, p);
                p.setShader(null);
            }
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(4);
            p.setColor(0x552E8BFF);
            cv.drawRoundRect(rf, 36, 36, p);
            p.setStyle(Paint.Style.FILL);

            int y = top + art + 110;
            p.setColor(Color.WHITE);
            p.setTextSize(52);
            p.setFakeBoldText(true);
            String name = s == null ? "我在听歌" : (s.name == null ? "这首歌" : s.name);
            cv.drawText(clip(name, 16), left, y, p);
            y += 52;
            p.setTextSize(30);
            p.setColor(0xB3D8E6F8);
            p.setFakeBoldText(false);
            cv.drawText(s == null || s.artist == null ? "" : clip(s.artist, 26), left, y, p);

            y = h - 190;
            p.setColor(0xFF2E8BFF);
            cv.drawRoundRect(new RectF(left, y, left + 236, y + 76), 38, 38, p);
            p.setColor(Color.WHITE);
            p.setTextSize(28);
            p.setFakeBoldText(true);
            cv.drawText("打开 YUMI 一起听", left + 26, y + 48, p);

            p.setTextSize(23);
            p.setColor(0x88D8E6F8);
            p.setFakeBoldText(false);
            cv.drawText("YUMI MUSIC · 官方音源", left, h - 54, p);

            File dir = new File(c.getCacheDir(), "share");
            if (!dir.exists()) dir.mkdirs();
            File f = new File(dir, "yumi_status_" + System.currentTimeMillis() + ".png");
            FileOutputStream out = new FileOutputStream(f);
            bm.compress(Bitmap.CompressFormat.PNG, 96, out);
            out.close();
            bm.recycle();
            return f;
        } catch (Throwable t) {
            return null;
        }
    }

    private static String clip(String s, int max) {
        if (s == null) return "";
        return s.length() <= max ? s : s.substring(0, max - 1) + "…";
    }
}
