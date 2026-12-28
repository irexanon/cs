package black.android.app.usage;


import com.silospace.reflection.annotation.BClassName;
import com.silospace.reflection.annotation.BConstructor;
import com.silospace.reflection.annotation.BField;

@BClassName("android.app.usage.StorageStats")
public interface StorageStats {
    @BConstructor
    StorageStats _new();

    @BField
    long cacheBytes();

    @BField
    long codeBytes();

    @BField
    long dataBytes();
}
