package black.android.content;

import android.os.IInterface;

import com.silospace.reflection.annotation.BClassName;
import com.silospace.reflection.annotation.BField;
import com.silospace.reflection.annotation.BStaticField;

@BClassName("android.content.ContentResolver")
public interface ContentResolver {
    @BStaticField
    IInterface sContentService();

    @BField
    String mPackageName();
}
