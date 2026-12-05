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
import java.util.List;

import yumi.music.model.Song;

/**
 * v435：站外分享。没有接微信 SDK（需要 AppID / 审核），因此：
 * 1) 文本 / 链接走系统 ACTION_SEND，可直接选微信、QQ、微博；
 * 2) 微信状态不是第三方分享目标，改为生成 1080x1920 状态图，再交给微信；
 * 3) 所有图片走 ShareProvider，避免 Android 7 的 file:// 崩溃。
 */
public class ShareUtil {

    /**
     * 站外分享统一落到 GitHub 最新 Release 页面：不会像某一次的 APK 直链那样过期，
     * 对方打开后永远能拿到当前最新版。
     */
    public static final String DOWNLOAD_URL =
            "https://github.com/z915088581/yumi-music-android/releases/latest";
    public static final String HOME = DOWNLOAD_URL;
    /** GitHub Pages 上的在线分享卡片，歌曲/歌单都通过 query 带过去。 */
    public static final String SHARE_BASE =
            "https://z915088581.github.io/yumi-music-android/share/";
    private static final int SHARE_TRACK_LIMIT = 60;

    public static String downloadUrl() {
        return DOWNLOAD_URL;
    }
    private static final int ACCENT = 0xFF2E8BFF;

    private static String oneLine(String value) {
        if (value == null) return "";
        return value.replace('\n', ' ').replace('\r', ' ').replace('\t', ' ').trim();
    }

    private static Uri.Builder shareBuilder() {
        return Uri.parse(SHARE_BASE).buildUpon();
    }

    /** 歌曲分享页：歌名、歌手、可选封面。 */
    public static String songShareUrl(Song s) {
        Uri.Builder b = shareBuilder().appendQueryParameter("t", "song");
        if (s != null) {
            b.appendQueryParameter("n", oneLine(s.name));
            b.appendQueryParameter("a", oneLine(s.artist));
            if (s.picUrl != null && s.picUrl.length() > 0) {
                b.appendQueryParameter("p", s.picUrl);
            }
        }
        return b.build().toString();
    }

    /** 歌单分享页：带前 60 首曲目摘要，完整曲目在 App 内查看。 */
    public static String playlistShareUrl(String name, List<Song> songs) {
        String title = name == null || name.trim().length() == 0 ? "我的歌单" : name.trim();
        int total = songs == null ? 0 : songs.size();
        Uri.Builder b = shareBuilder()
                .appendQueryParameter("t", "list")
                .appendQueryParameter("n", oneLine(title))
                .appendQueryParameter("c", String.valueOf(total));
        StringBuilder lines = new StringBuilder();
        if (songs != null) {
            int limit = Math.min(total, SHARE_TRACK_LIMIT);
            for (int i = 0; i < limit; i++) {
                Song s = songs.get(i);
                if (s == null || s.name == null || s.name.trim().length() == 0) continue;
                lines.append(oneLine(s.name)).append('\t')
                        .append(oneLine(s.artist)).append('\n');
            }
        }
        b.appendQueryParameter("s", lines.toString());
        return b.build().toString();
    }

    public static String songText(Song s) {
        if (s == null) return "我在用 YUMI 听歌，在线看看：" + songShareUrl(null);
        String name = s.name == null ? "这首歌" : s.name;
        String artist = s.artist == null ? "" : s.artist;
        return "我在 YUMI 听到《" + name + "》"
                + (artist.length() > 0 ? " - " + artist : "")
                + "，在线查看：" + songShareUrl(s);
    }

    /** 歌单分享文案：不再把几十首歌塞进消息，统一引导到在线分享页。 */
    public static String playlistText(String name, List<Song> songs) {
        String title = name == null || name.trim().length() == 0 ? "我的歌单" : name.trim();
        int total = songs == null ? 0 : songs.size();
        return "我在 YUMI 分享歌单《" + title + "》"
                + (total > 0 ? " · " + total + " 首" : "")
                + "，在线查看：" + playlistShareUrl(title, songs);
    }

    /** 系统分享面板（Context 版本，Compose 页面可直接用，不要求是 Activity）。 */
    public static void shareSong(Context c, Song s) {
        shareText(c, s == null ? "YUMI 音乐" : (s.name == null ? "YUMI 音乐" : s.name),
                songText(s));
    }

    public static void sharePlaylist(Context c, String name, List<Song> songs) {
        String title = name == null || name.trim().length() == 0 ? "我的歌单" : name.trim();
        shareText(c, "YUMI 歌单 · " + title, playlistText(title, songs));
    }

    private static void shareText(Context c, String subject, String text) {
        try {
            Intent i = new Intent(Intent.ACTION_SEND);
            i.setType("text/plain");
            i.putExtra(Intent.EXTRA_SUBJECT, subject);
            i.putExtra(Intent.EXTRA_TEXT, text);
            Intent chooser = Intent.createChooser(i, "分享到");
            if (!(c instanceof Activity)) chooser.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            c.startActivity(chooser);
        } catch (Throwable t) {
            Toast.makeText(c, "没有可用的分享应用", Toast.LENGTH_SHORT).show();
        }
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
