package black.android.content.pm;

import com.silospace.reflection.annotation.BClassName;
import com.silospace.reflection.annotation.BField;
import com.silospace.reflection.annotation.BMethod;
import com.silospace.reflection.annotation.BStaticMethod;

@BClassName("android.content.pm.PackageManager")
public interface PackageManager {
    @BStaticMethod
    void disableApplicationInfoCache();
}
