package black.android.renderscript;

import java.io.File;

import com.silospace.reflection.annotation.BClassName;
import com.silospace.reflection.annotation.BStaticMethod;

@BClassName("android.renderscript.RenderScriptCacheDir")
public interface RenderScriptCacheDir {
    @BStaticMethod
    void setupDiskCache(File File0);
}
