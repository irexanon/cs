package black.android.media;

import android.os.IInterface;
import com.silospace.reflection.annotation.BClassNameNotProcess;
import com.silospace.reflection.annotation.BFieldCheckNotProcess;
import com.silospace.reflection.annotation.BFieldNotProcess;
import com.silospace.reflection.annotation.BFieldSetNotProcess;
import java.lang.Object;
import java.lang.reflect.Field;

@BClassNameNotProcess("android.media.MediaRouter$Static")
public interface MediaRouterStaticContext {
  @BFieldSetNotProcess
  void _set_mAudioService(final Object value);

  @BFieldCheckNotProcess
  Field _check_mAudioService();

  @BFieldNotProcess
  IInterface mAudioService();
}
