#include <jni.h>
#include "StormLib.h"
#include <mutex>
#include <unordered_map>
#include <string>
#include <vector>
#include <cstdint>

namespace {
std::mutex gate;
struct Entry { HANDLE handle; jlong owner; bool archive; };
std::unordered_map<jlong,Entry> handles;
jlong nextId=1;
void fail(JNIEnv* env,const std::string& text){env->ThrowNew(env->FindClass("java/io/IOException"),text.c_str());}
Entry* lookup(JNIEnv* env,jlong id,bool archive){auto it=handles.find(id);if(it==handles.end()||it->second.archive!=archive){fail(env,"Closed or invalid StormLib handle");return nullptr;}return &it->second;}
struct Utf {JNIEnv* env;jstring source;const char* value;Utf(JNIEnv* e,jstring s):env(e),source(s),value(s?e->GetStringUTFChars(s,nullptr):nullptr){}~Utf(){if(value)env->ReleaseStringUTFChars(source,value);}};
}
extern "C" JNIEXPORT jlong JNICALL Java_com_etheller_warsmash_datasources_StormNative_openArchive(JNIEnv* env,jclass,jstring path){
 std::lock_guard<std::mutex> lock(gate);Utf name(env,path);if(!name.value){if(!env->ExceptionCheck())fail(env,"Missing archive path");return 0;}
 HANDLE archive=nullptr;
#ifdef _WIN32
 const jchar* wide=env->GetStringChars(path,nullptr);if(!wide)return 0;
 std::wstring windowsPath(reinterpret_cast<const wchar_t*>(wide),static_cast<size_t>(env->GetStringLength(path)));
 env->ReleaseStringChars(path,wide);
 bool opened=SFileOpenArchive(windowsPath.c_str(),0,MPQ_OPEN_READ_ONLY,&archive);
#else
 bool opened=SFileOpenArchive(name.value,0,MPQ_OPEN_READ_ONLY,&archive);
#endif
 if(!opened){fail(env,"StormLib cannot open archive: "+std::string(name.value)+" error="+std::to_string(SErrGetLastError()));return 0;}
 jlong id=nextId++;handles.emplace(id,Entry{archive,0,true});return id;
}
extern "C" JNIEXPORT jlong JNICALL Java_com_etheller_warsmash_datasources_StormNative_openFile(JNIEnv* env,jclass,jlong owner,jstring path){
 std::lock_guard<std::mutex> lock(gate);Entry* archive=lookup(env,owner,true);if(!archive)return 0;Utf name(env,path);if(!name.value){if(!env->ExceptionCheck())fail(env,"Missing MPQ path");return 0;}
 HANDLE file=nullptr;if(!SFileOpenFileEx(archive->handle,name.value,SFILE_OPEN_FROM_MPQ,&file)){
  DWORD error=SErrGetLastError();if(error==ERROR_FILE_NOT_FOUND)return 0;fail(env,"StormLib cannot open entry: "+std::string(name.value)+" error="+std::to_string(error));return 0;
 }
 jlong id=nextId++;handles.emplace(id,Entry{file,owner,false});return id;
}
extern "C" JNIEXPORT jlong JNICALL Java_com_etheller_warsmash_datasources_StormNative_fileSize(JNIEnv* env,jclass,jlong id){
 std::lock_guard<std::mutex> lock(gate);Entry* file=lookup(env,id,false);if(!file)return 0;DWORD high=0;DWORD low=SFileGetFileSize(file->handle,&high);if(low==SFILE_INVALID_SIZE&&SErrGetLastError()!=ERROR_SUCCESS){fail(env,"Cannot query MPQ entry size");return 0;}return static_cast<jlong>((static_cast<uint64_t>(high)<<32)|low);
}
extern "C" JNIEXPORT jint JNICALL Java_com_etheller_warsmash_datasources_StormNative_read(JNIEnv* env,jclass,jlong id,jbyteArray array,jint offset,jint length){
 std::lock_guard<std::mutex> lock(gate);Entry* file=lookup(env,id,false);if(!file)return -1;
 if(!array||offset<0||length<0||offset>env->GetArrayLength(array)-length){fail(env,"Invalid MPQ read range");return -1;}if(length==0)return 0;
 // Bounded temporary buffer prevents one JNI caller from allocating an entire map.
 DWORD wanted=static_cast<DWORD>(length>65536?65536:length),count=0;std::vector<char> buffer(wanted);
 bool ok=SFileReadFile(file->handle,buffer.data(),wanted,&count,nullptr);DWORD error=ok?ERROR_SUCCESS:SErrGetLastError();
 if(!ok&&error!=ERROR_HANDLE_EOF){fail(env,"StormLib entry read error="+std::to_string(error));return -1;}
 if(count)env->SetByteArrayRegion(array,offset,static_cast<jsize>(count),reinterpret_cast<jbyte*>(buffer.data()));return count?static_cast<jint>(count):-1;
}
extern "C" JNIEXPORT void JNICALL Java_com_etheller_warsmash_datasources_StormNative_closeFile(JNIEnv*,jclass,jlong id){
 std::lock_guard<std::mutex> lock(gate);auto it=handles.find(id);if(it!=handles.end()&&!it->second.archive){SFileCloseFile(it->second.handle);handles.erase(it);}
}
extern "C" JNIEXPORT void JNICALL Java_com_etheller_warsmash_datasources_StormNative_closeArchive(JNIEnv*,jclass,jlong id){
 std::lock_guard<std::mutex> lock(gate);auto found=handles.find(id);if(found==handles.end()||!found->second.archive)return;
 for(auto it=handles.begin();it!=handles.end();){if(!it->second.archive&&it->second.owner==id){SFileCloseFile(it->second.handle);it=handles.erase(it);}else ++it;}
 SFileCloseArchive(found->second.handle);handles.erase(found);
}
extern "C" JNIEXPORT jstring JNICALL Java_com_etheller_warsmash_datasources_StormNative_version(JNIEnv* env,jclass){return env->NewStringUTF(STORMLIB_VERSION_STRING);}
