package black.android.os;

import android.os.Handler.Callback;

import com.silospace.reflection.annotation.BClassName;
import com.silospace.reflection.annotation.BField;

@BClassName("android.os.Handler")
public interface Handler {
    @BField
    Callback mCallback();
}
