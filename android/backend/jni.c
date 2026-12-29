#include <jni.h>
#include <stdlib.h>
#include <string.h>
extern char* MPGAndroidStart(char*);
extern char* MPGAndroidCall(char*,char*);
extern char* MPGAndroidDrain(void);
extern void MPGAndroidFree(void*);
static char* copy_utf8(JNIEnv *e,jbyteArray a) {
  if(!a) return calloc(1,1);
  jsize n=(*e)->GetArrayLength(e,a); char *s=calloc((size_t)n+1,1);
  if(s&&n) (*e)->GetByteArrayRegion(e,a,0,n,(jbyte*)s); return s;
}
static jbyteArray reply(JNIEnv* e,char* s) {
 if(!s)return NULL; jsize n=(jsize)strlen(s); jbyteArray a=(*e)->NewByteArray(e,n);
 if(a&&n)(*e)->SetByteArrayRegion(e,a,0,n,(jbyte*)s); MPGAndroidFree(s);return a;
}
JNIEXPORT jbyteArray JNICALL Java_lei_myplayergo_core_NativeBridge_startNative(JNIEnv* e,jobject o,jbyteArray config){
 char *c=copy_utf8(e,config);if(!c)return NULL;char *s=MPGAndroidStart(c);free(c);return reply(e,s);
}
JNIEXPORT jbyteArray JNICALL Java_lei_myplayergo_core_NativeBridge_callNative(JNIEnv* e,jobject o,jbyteArray method,jbyteArray args){
 char *m=copy_utf8(e,method),*a=copy_utf8(e,args);if(!m||!a){free(m);free(a);return NULL;}char *s=MPGAndroidCall(m,a);free(m);free(a);return reply(e,s);
}
JNIEXPORT jbyteArray JNICALL Java_lei_myplayergo_core_NativeBridge_drainNative(JNIEnv* e,jobject o){return reply(e,MPGAndroidDrain());}
