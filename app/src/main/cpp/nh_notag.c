#include <dlfcn.h>
#include <stddef.h>

typedef int (*mallopt_fn)(int, int);
typedef int (*android_mallopt_fn)(int, void *, size_t);

__attribute__((constructor))
static void nh_disable_tagged_pointers(void) {
    mallopt_fn fn_mallopt = (mallopt_fn)dlsym(RTLD_DEFAULT, "mallopt");
    if (fn_mallopt) {
        // Android 12+ (API 31+): M_BIONIC_SET_HEAP_TAGGING_LEVEL = -204, M_HEAP_TAGGING_LEVEL_NONE = 0
        fn_mallopt(-204, 0);
    }
    android_mallopt_fn fn_amallopt = (android_mallopt_fn)dlsym(RTLD_DEFAULT, "android_mallopt");
    if (fn_amallopt) {
        // Android 11 (API 30): M_SET_HEAP_TAGGING_LEVEL opcode = 8
        int level = 0;
        fn_amallopt(8, &level, sizeof(level));
    }
}
