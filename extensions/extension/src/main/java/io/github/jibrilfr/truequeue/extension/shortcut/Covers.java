package io.github.jibrilfr.truequeue.extension.shortcut;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;

import androidx.annotation.Nullable;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.net.URL;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.security.GeneralSecurityException;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Consumer;

import javax.net.ssl.HttpsURLConnection;
import javax.net.ssl.SSLContext;

import io.github.jibrilfr.truequeue.extension.app.Log;

/** The picture of the shortcut. It is kept on the device, so it is there at once and without a network. */
final class Covers {

    /** The servers that have the pictures of the app. */
    private static final List<String> HOSTS = List.of(".googleusercontent.com", ".ggpht.com", ".ytimg.com", ".gstatic.com");
    private static final String ANDROID_SECURITY = "AndroidOpenSSL";
    private static final String FILE_PREFIX = "truequeue_cover_";
    private static final int TIMEOUT_MS = 10_000;
    private static final int MAXIMUM_BYTES = 2_000_000;

    private static final ExecutorService WORKER = Executors.newSingleThreadExecutor();
    private static final Handler MAIN = new Handler(Looper.getMainLooper());

    private Covers() {
    }

    /** @param shown Gets the picture on the main thread. It is not called if there is none. */
    static void load(Context context, String url, Consumer<Bitmap> shown) {
        if (!isAllowed(url)) return;
        WORKER.execute(() -> {
            try {
                Bitmap cover = read(context, url);
                if (cover != null) MAIN.post(() -> shown.accept(cover));
            } catch (Exception ex) {
                // Whatever happens, the button keeps its icon. Opening the playlist or the app tries again.
                Log.error("Could not load the cover", ex);
            }
        });
    }

    static boolean isAllowed(String url) {
        Uri uri = Uri.parse(url);
        String host = uri.getHost();
        return "https".equals(uri.getScheme()) && host != null && HOSTS.stream().anyMatch(host::endsWith);
    }

    @Nullable
    private static Bitmap read(Context context, String url) throws IOException, GeneralSecurityException {
        File folder = context.getFilesDir();
        File file = new File(folder, FILE_PREFIX + Integer.toHexString(url.hashCode()));
        if (file.exists()) {
            Bitmap saved = BitmapFactory.decodeFile(file.getPath());
            if (saved != null) return saved;
        }

        byte[] data = download(url);
        Bitmap cover = BitmapFactory.decodeByteArray(data, 0, data.length);
        if (cover == null) return null;
        File[] old = folder.listFiles((parent, name) -> name.startsWith(FILE_PREFIX));
        if (old != null) for (File other : old) Files.deleteIfExists(other.toPath());
        File unfinished = new File(folder, FILE_PREFIX + "new");
        Files.write(unfinished.toPath(), data);
        Files.move(unfinished.toPath(), file.toPath(), StandardCopyOption.REPLACE_EXISTING);
        return cover;
    }

    private static byte[] download(String url) throws IOException, GeneralSecurityException {
        HttpsURLConnection connection = (HttpsURLConnection) new URL(url).openConnection();
        // The app replaces the one of Android by one that needs the services of Google.
        SSLContext security = SSLContext.getInstance("TLS", ANDROID_SECURITY);
        security.init(null, null, null);
        connection.setSSLSocketFactory(security.getSocketFactory());
        connection.setConnectTimeout(TIMEOUT_MS);
        connection.setReadTimeout(TIMEOUT_MS);
        try (InputStream input = connection.getInputStream()) {
            ByteArrayOutputStream output = new ByteArrayOutputStream();
            byte[] part = new byte[8192];
            int length;
            while ((length = input.read(part)) != -1) {
                output.write(part, 0, length);
                if (output.size() > MAXIMUM_BYTES) throw new IOException("The picture is too big");
            }
            return output.toByteArray();
        } finally {
            connection.disconnect();
        }
    }
}
