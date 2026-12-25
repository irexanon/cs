package com.silospace.engine.core.system.am;

import android.content.ClipData;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ProviderInfo;
import android.net.Uri;
import android.os.Bundle;
import android.os.CancellationSignal;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.ParcelFileDescriptor;
import android.util.Log;
import android.webkit.MimeTypeMap;

import androidx.core.content.FileProvider;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

import com.silospace.engine.CloneSpaceCore;
import com.silospace.engine.core.system.pm.BPackageManagerService;

/**
 * Forwards activity intents that cannot be resolved inside a clone space
 * (share sheets, browser links, dialer, external apps) to the host system.
 * In-space intents never reach here: ActivityStack only calls this when
 * virtual resolution returned nothing.
 */
final class ExternalIntentForwarder {

    private static final String TAG = "ExternalIntentFwd";
    private static final long MAX_COPY_BYTES = 100L * 1024 * 1024;

    private static final Set<String> FORWARDABLE_ACTIONS = new HashSet<>();
    private static final Set<String> RESULT_ACTIONS = new HashSet<>();

    static {
        FORWARDABLE_ACTIONS.add(Intent.ACTION_VIEW);
        FORWARDABLE_ACTIONS.add(Intent.ACTION_SEND);
        FORWARDABLE_ACTIONS.add(Intent.ACTION_SEND_MULTIPLE);
        FORWARDABLE_ACTIONS.add(Intent.ACTION_CHOOSER);
        FORWARDABLE_ACTIONS.add(Intent.ACTION_DIAL);
        FORWARDABLE_ACTIONS.add(Intent.ACTION_SENDTO);
        FORWARDABLE_ACTIONS.add(Intent.ACTION_EDIT);
        FORWARDABLE_ACTIONS.add(Intent.ACTION_INSERT);
        FORWARDABLE_ACTIONS.add(Intent.ACTION_SEARCH);
        FORWARDABLE_ACTIONS.add(Intent.ACTION_WEB_SEARCH);
        FORWARDABLE_ACTIONS.add(Intent.ACTION_CALL);
        FORWARDABLE_ACTIONS.add("android.intent.action.SENDTO");
        // Result-expecting pickers: only forwarded when caller does not
        // expect a result (requestCode == -1), since the result cannot
        // be delivered back into the space.
        RESULT_ACTIONS.add(Intent.ACTION_OPEN_DOCUMENT);
        RESULT_ACTIONS.add(Intent.ACTION_GET_CONTENT);
        RESULT_ACTIONS.add(Intent.ACTION_PICK);
        RESULT_ACTIONS.add(Intent.ACTION_CREATE_DOCUMENT);
    }

    private ExternalIntentForwarder() {
    }

    /**
     * @return true if the intent was handed to the host system.
     */
    static boolean tryForward(int userId, Intent intent, int requestCode) {
        if (intent == null) {
            return false;
        }
        try {
            if (!isForwardable(userId, intent, requestCode)) {
                return false;
            }
            Context host = CloneSpaceCore.getContext();
            if (host == null) {
                return false;
            }
            Intent forward = prepareForwardIntent(userId, intent);
            forward.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            // Post to main thread: startActivityLocked usually runs on a
            // binder thread; host startActivity is safer from main.
            new Handler(Looper.getMainLooper()).post(() -> {
                try {
                    host.startActivity(forward);
                    Log.d(TAG, "Forwarded external intent: " + forward.getAction()
                            + " " + forward.getComponent() + " " + forward.getData());
                } catch (Exception e) {
                    Log.w(TAG, "External intent forward failed: " + forward, e);
                }
            });
            return true;
        } catch (Exception e) {
            Log.w(TAG, "tryForward failed", e);
            return false;
        }
    }

    private static boolean isForwardable(int userId, Intent intent, int requestCode) {
        // Never forward home/launcher intents.
        if (Intent.ACTION_MAIN.equals(intent.getAction())
                && intent.hasCategory(Intent.CATEGORY_LAUNCHER)) {
            return false;
        }
        if (intent.hasCategory(Intent.CATEGORY_HOME)) {
            return false;
        }

        ComponentName comp = intent.getComponent();
        String targetPkg = comp != null ? comp.getPackageName() : intent.getPackage();
        if (targetPkg != null) {
            // Explicit target: only when not installed in this space,
            // installed on host, and not the host itself (loop guard).
            if (targetPkg.equals(CloneSpaceCore.getHostPkg())
                    || targetPkg.equals("com.silospace.engine")) {
                return false;
            }
            if (BPackageManagerService.get().isInstalled(targetPkg, userId)) {
                return false;
            }
            return isHostInstalled(targetPkg);
        }

        String action = intent.getAction();
        if (action == null) {
            return false;
        }
        if (RESULT_ACTIONS.contains(action)) {
            return requestCode == -1;
        }
        if (Intent.ACTION_CHOOSER.equals(action)) {
            Intent nested = intent.getParcelableExtra(Intent.EXTRA_INTENT);
            return nested != null && isForwardable(userId, nested, requestCode);
        }
        return FORWARDABLE_ACTIONS.contains(action);
    }

    private static boolean isHostInstalled(String pkg) {
        try {
            CloneSpaceCore.getContext().getPackageManager().getPackageInfo(pkg, 0);
            return true;
        } catch (PackageManager.NameNotFoundException e) {
            return false;
        } catch (Exception e) {
            return false;
        }
    }

    /** Copy intent, strip virtual-only extras, rewrite content URIs. */
    private static Intent prepareForwardIntent(int userId, Intent intent) {
        Intent forward = new Intent(intent);
        Bundle extras = forward.getExtras();
        if (extras != null) {
            for (String key : new ArrayList<>(extras.keySet())) {
                if (key.startsWith("_B_|_")) {
                    forward.removeExtra(key);
                }
            }
        }
        rewriteStreams(userId, forward);
        if (Intent.ACTION_CHOOSER.equals(forward.getAction())) {
            Intent nested = forward.getParcelableExtra(Intent.EXTRA_INTENT);
            if (nested != null) {
                Intent nestedCopy = new Intent(nested);
                rewriteStreams(userId, nestedCopy);
                forward.putExtra(Intent.EXTRA_INTENT, nestedCopy);
            }
        }
        if (forward.getData() != null || forward.getClipData() != null
                || forward.hasExtra(Intent.EXTRA_STREAM)) {
            forward.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        }
        return forward;
    }

    @SuppressWarnings("unchecked")
    private static void rewriteStreams(int userId, Intent intent) {
        // EXTRA_STREAM single
        Object stream = intent.getParcelableExtra(Intent.EXTRA_STREAM);
        if (stream instanceof Uri) {
            Uri rewritten = rewriteUri(userId, (Uri) stream, intent.getType());
            if (rewritten != null) {
                intent.putExtra(Intent.EXTRA_STREAM, rewritten);
            }
        } else if (stream instanceof ArrayList) {
            ArrayList<Uri> list = (ArrayList<Uri>) stream;
            ArrayList<Uri> out = new ArrayList<>(list.size());
            for (Uri uri : list) {
                Uri rewritten = uri != null ? rewriteUri(userId, uri, intent.getType()) : null;
                out.add(rewritten != null ? rewritten : uri);
            }
            intent.putParcelableArrayListExtra(Intent.EXTRA_STREAM, out);
        }
        // Intent data
        Uri data = intent.getData();
        if (data != null && "content".equals(data.getScheme())) {
            Uri rewritten = rewriteUri(userId, data, intent.getType());
            if (rewritten != null) {
                intent.setDataAndType(rewritten, intent.getType());
            }
        }
        // ClipData
        ClipData clip = intent.getClipData();
        if (clip != null && clip.getItemCount() > 0) {
            ClipData newClip = null;
            for (int i = 0; i < clip.getItemCount(); i++) {
                ClipData.Item item = clip.getItemAt(i);
                Uri uri = item.getUri();
                if (uri != null && "content".equals(uri.getScheme())) {
                    Uri rewritten = rewriteUri(userId, uri, intent.getType());
                    if (rewritten != null) {
                        uri = rewritten;
                    }
                }
                ClipData.Item newItem = new ClipData.Item(
                        item.getText(), item.getHtmlText(), item.getIntent(), uri);
                if (newClip == null) {
                    newClip = new ClipData(clip.getDescription(), newItem);
                } else {
                    newClip.addItem(newItem);
                }
            }
            if (newClip != null) {
                intent.setClipData(newClip);
            }
        }
    }

    /**
     * Copy a virtual content URI into host cache and expose it via the
     * host FileProvider so external apps can read it. Returns null when
     * no rewrite is needed/possible (caller keeps original URI).
     */
    private static Uri rewriteUri(int userId, Uri uri, String mimeType) {
        if (uri == null || !"content".equals(uri.getScheme())) {
            return null;
        }
        String authority = uri.getAuthority();
        if (authority == null || authority.equals(CloneSpaceCore.getHostPkg() + ".fileprovider")) {
            return null;
        }
        // Only rewrite authorities owned by virtual-installed providers;
        // system authorities (media, downloads) are readable as-is.
        ProviderInfo provider = null;
        try {
            provider = BPackageManagerService.get().resolveContentProvider(authority, 0, userId);
        } catch (Exception ignored) {
        }
        if (provider == null) {
            return null;
        }

        InputStream in = openVirtualUri(provider, uri);
        if (in == null) {
            // Best effort: host resolver (works if authority also exists
            // on host and grants access).
            try {
                in = CloneSpaceCore.getContext().getContentResolver().openInputStream(uri);
            } catch (Exception e) {
                Log.w(TAG, "Cannot open virtual uri " + uri, e);
            }
        }
        if (in == null) {
            return null;
        }
        try {
            Context host = CloneSpaceCore.getContext();
            File dir = new File(host.getCacheDir(), "external_share");
            if (!dir.exists() && !dir.mkdirs()) {
                return null;
            }
            String ext = extensionFor(mimeType, uri);
            File out = new File(dir, "share_" + UUID.randomUUID() + ext);
            long total = 0;
            try (InputStream input = in; FileOutputStream fos = new FileOutputStream(out)) {
                byte[] buf = new byte[64 * 1024];
                int n;
                while ((n = input.read(buf)) > 0) {
                    total += n;
                    if (total > MAX_COPY_BYTES) {
                        Log.w(TAG, "Share copy exceeds cap, aborting rewrite: " + uri);
                        //noinspection ResultOfMethodCallIgnored
                        out.delete();
                        return null;
                    }
                    fos.write(buf, 0, n);
                }
            }
            return FileProvider.getUriForFile(
                    host, CloneSpaceCore.getHostPkg() + ".fileprovider", out);
        } catch (Exception e) {
            Log.w(TAG, "Rewrite uri failed: " + uri, e);
            return null;
        }
    }

    private static String extensionFor(String mimeType, Uri uri) {
        if (mimeType != null) {
            String ext = MimeTypeMap.getSingleton().getExtensionFromMimeType(mimeType);
            if (ext != null && !ext.isEmpty()) {
                return "." + ext;
            }
        }
        String segment = uri.getLastPathSegment();
        if (segment != null) {
            int dot = segment.lastIndexOf('.');
            if (dot > 0 && dot < segment.length() - 1) {
                String ext = segment.substring(dot + 1).replaceAll("[^A-Za-z0-9]", "");
                if (!ext.isEmpty() && ext.length() <= 8) {
                    return "." + ext;
                }
            }
        }
        return "";
    }

    /**
     * Open a virtual provider file through the engine's provider service.
     * Runs on the caller's (binder) thread so Binder.getCallingPid() in
     * acquireContentProviderClient still identifies the virtual caller.
     */
    private static InputStream openVirtualUri(ProviderInfo provider, Uri uri) {
        try {
            IBinder binder = BActivityManagerService.get().acquireContentProviderClient(provider);
            if (binder == null) {
                return null;
            }
            Class<?> stub = Class.forName("android.content.IContentProvider$Stub");
            Object providerClient = stub.getMethod("asInterface", IBinder.class)
                    .invoke(null, binder);
            if (providerClient == null) {
                return null;
            }
            ParcelFileDescriptor pfd = invokeOpenFile(providerClient, uri);
            if (pfd == null) {
                return null;
            }
            return new ParcelFileDescriptor.AutoCloseInputStream(pfd);
        } catch (Exception e) {
            Log.w(TAG, "openVirtualUri failed: " + uri, e);
            return null;
        }
    }

    private static ParcelFileDescriptor invokeOpenFile(Object providerClient, Uri uri)
            throws Exception {
        // API 30+: openFile(AttributionSource, Uri, String, CancellationSignal)
        try {
            Class<?> attributionSource = Class.forName("android.content.AttributionSource");
            Class<?> builder = Class.forName("android.content.AttributionSource$Builder");
            Object b = builder.getConstructor(int.class)
                    .newInstance(android.os.Process.myUid());
            builder.getMethod("setPackageName", String.class)
                    .invoke(b, CloneSpaceCore.getHostPkg());
            Object source = builder.getMethod("build").invoke(b);
            Method m = providerClient.getClass().getMethod("openFile",
                    attributionSource, Uri.class, String.class, CancellationSignal.class);
            return (ParcelFileDescriptor) m.invoke(providerClient, source, uri, "r", null);
        } catch (NoSuchMethodException | ClassNotFoundException e) {
            // Pre-API 30: openFile(String, Uri, String, CancellationSignal)
            Method m = providerClient.getClass().getMethod("openFile",
                    String.class, Uri.class, String.class, CancellationSignal.class);
            return (ParcelFileDescriptor) m.invoke(
                    providerClient, CloneSpaceCore.getHostPkg(), uri, "r", null);
        }
    }
}
