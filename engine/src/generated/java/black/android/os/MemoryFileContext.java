package black.android.os;

import com.silospace.reflection.annotation.BClassNameNotProcess;
import com.silospace.reflection.annotation.BMethodCheckNotProcess;
import java.io.FileDescriptor;
import java.lang.reflect.Method;

@BClassNameNotProcess("android.os.MemoryFile")
public interface MemoryFileContext {
  @BMethodCheckNotProcess
  Method _check_getFileDescriptor();

  FileDescriptor getFileDescriptor();
}
