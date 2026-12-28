package black.android.content;

import com.silospace.reflection.annotation.BClassName;
import com.silospace.reflection.annotation.BField;


@BClassName("android.content.AttributionSourceState")
public interface AttributionSourceState {
    @BField
    String packageName();

    @BField
    int uid();
}
