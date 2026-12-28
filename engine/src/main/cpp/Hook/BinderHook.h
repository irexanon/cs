



#ifndef CLONESPACE_BINDERHOOK_H
#define CLONESPACE_BINDERHOOK_H


#include "BaseHook.h"

class BinderHook : public BaseHook{
public:
    static void init(JNIEnv *env);
};

#endif 
