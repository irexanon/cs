package black.android.view;

import java.io.File;

import com.silospace.reflection.annotation.BClassName;
import com.silospace.reflection.annotation.BStaticMethod;

@BClassName("android.view.ThreadedRenderer")
public interface ThreadedRenderer {
    @BStaticMethod
    void setupDiskCache(File File0);
}
