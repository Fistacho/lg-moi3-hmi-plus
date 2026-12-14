/* Independent NV12 producer; uses the repository's proven IVI/EGL surface path.
 * No primary surface capture or changes to the compositor are involved. */
#include "cluster_surface.h"
#include "cluster_layout.h"
#include "cluster_video_geometry.h"
#include <stdio.h>
#include <string.h>
#include <wayland-client.h>
#include <wayland-egl.h>
#include <EGL/egl.h>
#include <GLES2/gl2.h>
#include "ivi-application-client-protocol.h"

#define WIDTH 1280
#define HEIGHT 480
struct surface_target {
    struct wl_surface *surface;
    struct ivi_surface *ivi;
    struct wl_egl_window *window;
    EGLSurface drawable;
    uint32_t id;
};
static struct {
    struct wl_display *display;
    struct wl_registry *registry;
    struct wl_compositor *compositor;
    struct ivi_application *application;
    struct surface_target map;
    const struct surface_target *current;
    EGLDisplay egl;
    EGLContext context;
    EGLConfig egl_config;
    GLuint program, textures[2];
    GLint position, uv, y_sampler, uv_sampler;
    int ready,has_frame;
    GLfloat tex_u,tex_top,tex_bottom;
    struct cluster_config config;
} s;

static void global(void *data, struct wl_registry *registry, uint32_t name,
                   const char *interface, uint32_t version)
{
    (void)data; (void)version;
    if (!strcmp(interface, "wl_compositor"))
        s.compositor = wl_registry_bind(registry, name, &wl_compositor_interface, 1);
    else if (!strcmp(interface, "ivi_application"))
        s.application = wl_registry_bind(registry, name, &ivi_application_interface, 1);
}
static void removed(void *data, struct wl_registry *registry, uint32_t name)
{ (void)data; (void)registry; (void)name; }
static const struct wl_registry_listener registry_listener = {global, removed};
static void configured(void *data, struct ivi_surface *surface, int32_t w, int32_t h)
{
    (void)data; (void)surface;
    if(s.config.log_level>=2)fprintf(stderr, "SURFACE_CONFIGURE requested=%dx%d output=1280x480\n", w, h);
}
static const struct ivi_surface_listener surface_listener = {configured};

static int create_target(struct surface_target *target, uint32_t id)
{
    target->id=id;
    target->surface=wl_compositor_create_surface(s.compositor);
    if(!target->surface)return -1;
    target->ivi=ivi_application_surface_create(s.application,id,target->surface);
    if(!target->ivi)return -1;
    ivi_surface_add_listener(target->ivi,&surface_listener,NULL);
    target->window=wl_egl_window_create(target->surface,WIDTH,HEIGHT);
    if(!target->window)return -1;
    target->drawable=eglCreateWindowSurface(s.egl,s.egl_config,(EGLNativeWindowType)target->window,NULL);
    return target->drawable==EGL_NO_SURFACE?-1:0;
}

static int activate_target(const struct surface_target *target)
{
    if(s.current==target)return 0;
    if(!eglMakeCurrent(s.egl,target->drawable,target->drawable,s.context))return -1;
    s.current=target;
    return 0;
}

static void destroy_target(struct surface_target *target)
{
    if(target->drawable!=EGL_NO_SURFACE)eglDestroySurface(s.egl,target->drawable);
    if(target->window)wl_egl_window_destroy(target->window);
    if(target->ivi)ivi_surface_destroy(target->ivi);
    if(target->surface)wl_surface_destroy(target->surface);
    memset(target,0,sizeof(*target));
}

static GLuint shader(GLenum type, const char *source)
{
    GLuint object = glCreateShader(type);
    glShaderSource(object, 1, &source, NULL);
    glCompileShader(object);
    GLint ok = 0; glGetShaderiv(object, GL_COMPILE_STATUS, &ok);
    if (!ok) {
        char log[1024]; glGetShaderInfoLog(object, sizeof(log), NULL, log);
        fprintf(stderr, "SURFACE_SHADER_ERROR %s\n", log);
        glDeleteShader(object); return 0;
    }
    return object;
}

static int prepare_rendering(void)
{
    const char *vs = "attribute vec2 p; attribute vec2 t; varying vec2 v;"
                     "void main(){v=t;gl_Position=vec4(p,0.,1.);}";
    /* Limited-range BT.601 conversion; validate colorimetry on the live stream. */
    const char *fs = "precision mediump float; varying vec2 v;"
                     "uniform sampler2D ytex; uniform sampler2D uvtex;"
                     "void main(){float y=1.16438356*(texture2D(ytex,v).r-0.0627451);"
                     "vec2 c=texture2D(uvtex,v).ra-vec2(0.5019608);"
                     "gl_FragColor=vec4(y+1.59602678*c.y,y-0.39176229*c.x-0.81296765*c.y,"
                     "y+2.01723214*c.x,1.);}";
    GLuint vertex = shader(GL_VERTEX_SHADER, vs), fragment = shader(GL_FRAGMENT_SHADER, fs);
    if (!vertex || !fragment) {if(vertex)glDeleteShader(vertex); if(fragment)glDeleteShader(fragment); return -1;}
    s.program = glCreateProgram(); glAttachShader(s.program,vertex); glAttachShader(s.program,fragment);
    glLinkProgram(s.program); glDeleteShader(vertex); glDeleteShader(fragment);
    GLint linked; glGetProgramiv(s.program,GL_LINK_STATUS,&linked);
    if (!linked) return -1;
    s.position=glGetAttribLocation(s.program,"p"); s.uv=glGetAttribLocation(s.program,"t");
    s.y_sampler=glGetUniformLocation(s.program,"ytex"); s.uv_sampler=glGetUniformLocation(s.program,"uvtex");
    if(s.position<0 || s.uv<0 || s.y_sampler<0 || s.uv_sampler<0)return -1;
    glGenTextures(2,s.textures);
    for(unsigned i=0;i<2;i++) {
        glActiveTexture(GL_TEXTURE0+i); glBindTexture(GL_TEXTURE_2D,s.textures[i]);
        glTexParameteri(GL_TEXTURE_2D,GL_TEXTURE_MIN_FILTER,GL_LINEAR);
        glTexParameteri(GL_TEXTURE_2D,GL_TEXTURE_MAG_FILTER,GL_LINEAR);
        glTexParameteri(GL_TEXTURE_2D,GL_TEXTURE_WRAP_S,GL_CLAMP_TO_EDGE);
        glTexParameteri(GL_TEXTURE_2D,GL_TEXTURE_WRAP_T,GL_CLAMP_TO_EDGE);
    }
    glViewport(0,0,WIDTH,HEIGHT); glClearColor(0,0,0,1);
    return glGetError()==GL_NO_ERROR?0:-1;
}

int cluster_surface_set_config(const struct cluster_config *config)
{
    if(!config || !cluster_config_valid(config))return -1;
    s.config=*config;
    if(config->log_level>=1)
        fprintf(stderr,"CONFIG_SURFACE x=%d y=%d margins=%d,%d,%d,%d output=1280x480\n",
            config->offset_x,config->offset_y,config->margin_top,config->margin_bottom,
            config->margin_left,config->margin_right);
    return 0;
}

int cluster_surface_open(uint32_t surface_id)
{
    if (s.display) return -1;
    s.config=cluster_config_defaults(1);
    s.egl = EGL_NO_DISPLAY; s.context = EGL_NO_CONTEXT;
    s.display = wl_display_connect(NULL);
    if (!s.display) goto failed;
    s.registry = wl_display_get_registry(s.display);
    wl_registry_add_listener(s.registry, &registry_listener, NULL);
    if (wl_display_roundtrip(s.display) < 0 || !s.compositor || !s.application) goto failed;
    s.egl = eglGetDisplay((EGLNativeDisplayType)s.display);
    if (s.egl == EGL_NO_DISPLAY || !eglInitialize(s.egl, NULL, NULL) ||
        !eglBindAPI(EGL_OPENGL_ES_API)) goto failed;
    EGLint attrs[] = {EGL_SURFACE_TYPE,EGL_WINDOW_BIT,EGL_RENDERABLE_TYPE,EGL_OPENGL_ES2_BIT,
                     EGL_RED_SIZE,8,EGL_GREEN_SIZE,8,EGL_BLUE_SIZE,8,EGL_ALPHA_SIZE,8,EGL_NONE};
    EGLConfig config; EGLint count;
    if (!eglChooseConfig(s.egl, attrs, &config, 1, &count) || count != 1) goto failed;
    s.egl_config=config;
    EGLint ctx[] = {EGL_CONTEXT_CLIENT_VERSION,2,EGL_NONE};
    s.context = eglCreateContext(s.egl, config, EGL_NO_CONTEXT, ctx);
    if(s.context==EGL_NO_CONTEXT || create_target(&s.map,surface_id) || activate_target(&s.map))goto failed;
    if(prepare_rendering())goto failed;
    glClear(GL_COLOR_BUFFER_BIT);
    if(glGetError()!=GL_NO_ERROR || !eglSwapBuffers(s.egl,s.map.drawable))goto failed;
    s.ready=1;
    fprintf(stderr,"SURFACE_READY id=%u width=1280 height=480\n",surface_id);
    return 0;
failed:
    fprintf(stderr,"SURFACE_OPEN_FAILED egl=%#x\n",eglGetError());
    cluster_surface_close(); return -1;
}

int cluster_surface_restart(void)
{
    if(!s.ready)return -1;
    uint32_t map_id=s.map.id;
    if(!eglMakeCurrent(s.egl,EGL_NO_SURFACE,EGL_NO_SURFACE,EGL_NO_CONTEXT))return -1;
    s.current=NULL;s.ready=0;
    destroy_target(&s.map);
    if(wl_display_roundtrip(s.display)<0)return -1;
    if(create_target(&s.map,map_id)||activate_target(&s.map))return -1;
    s.ready=1;glViewport(0,0,WIDTH,HEIGHT);
    if(s.has_frame)return cluster_surface_redraw();
    glClear(GL_COLOR_BUFFER_BIT);return eglSwapBuffers(s.egl,s.map.drawable)?0:-1;
}

int cluster_surface_frame(const unsigned char *nv12, size_t bytes, unsigned width,
                          unsigned height, unsigned stride, unsigned slice_height)
{
    /* Deliberately accept only the verified coded geometry. Never stretch or
     * accidentally publish a 720-line output surface when negotiation changes. */
    if(!s.ready || !nv12 || width!=1280 || height!=CLUSTER_CODED_HEIGHT || stride<width ||
       slice_height<height || stride>4096 || slice_height>4096 ||
       (stride&1) || (slice_height&1) || bytes<(size_t)stride*slice_height*3/2) return -1;
    glPixelStorei(GL_UNPACK_ALIGNMENT,1);
    glActiveTexture(GL_TEXTURE0); glBindTexture(GL_TEXTURE_2D,s.textures[0]);
    glTexImage2D(GL_TEXTURE_2D,0,GL_LUMINANCE,stride,slice_height,0,GL_LUMINANCE,GL_UNSIGNED_BYTE,nv12);
    glActiveTexture(GL_TEXTURE1); glBindTexture(GL_TEXTURE_2D,s.textures[1]);
    glTexImage2D(GL_TEXTURE_2D,0,GL_LUMINANCE_ALPHA,stride/2,slice_height/2,0,GL_LUMINANCE_ALPHA,
                 GL_UNSIGNED_BYTE,nv12+(size_t)stride*slice_height);
    /* Reuse these uploaded textures for settings-only redraws, including idle maps. */
    s.tex_u=(GLfloat)width/stride;s.tex_top=(GLfloat)CLUSTER_CROP_TOP/slice_height;s.tex_bottom=(GLfloat)CLUSTER_CROP_BOTTOM/slice_height;s.has_frame=1;
    return cluster_surface_redraw();
}

int cluster_surface_redraw(void)
{
    if(!s.ready)return -1;
    if(!s.has_frame)return 0;
    struct cluster_rect rect=cluster_layout(&s.config);
    GLfloat left=2.f*rect.x/WIDTH-1.f,right=2.f*(rect.x+rect.width)/WIDTH-1.f;
    GLfloat upper=1.f-2.f*rect.y/HEIGHT,lower=1.f-2.f*(rect.y+rect.height)/HEIGHT;
    const GLfloat positions[]={left,lower, right,lower, left,upper, right,upper};
    const GLfloat texcoords[]={0,s.tex_bottom, s.tex_u,s.tex_bottom, 0,s.tex_top, s.tex_u,s.tex_top};
    /* Keep reserved margins black even after applying an image offset. */
    glDisable(GL_SCISSOR_TEST);glClear(GL_COLOR_BUFFER_BIT);
    glScissor(s.config.margin_left,s.config.margin_bottom,
              WIDTH-s.config.margin_left-s.config.margin_right,
              HEIGHT-s.config.margin_top-s.config.margin_bottom);
    glEnable(GL_SCISSOR_TEST);
    glUseProgram(s.program); glUniform1i(s.y_sampler,0); glUniform1i(s.uv_sampler,1);
    glVertexAttribPointer(s.position,2,GL_FLOAT,GL_FALSE,0,positions);
    glVertexAttribPointer(s.uv,2,GL_FLOAT,GL_FALSE,0,texcoords);
    glEnableVertexAttribArray(s.position); glEnableVertexAttribArray(s.uv);
    glDrawArrays(GL_TRIANGLE_STRIP,0,4);
    if(glGetError()!=GL_NO_ERROR)return -1;
    glDisable(GL_SCISSOR_TEST);
    if(!eglSwapBuffers(s.egl,s.map.drawable))return -1;
    return wl_display_dispatch_pending(s.display)<0?-1:0;
}

void cluster_surface_close(void)
{
    if(s.egl!=EGL_NO_DISPLAY) {
        if(s.context!=EGL_NO_CONTEXT) {
            glDeleteTextures(2,s.textures); if(s.program)glDeleteProgram(s.program);
        }
        eglMakeCurrent(s.egl,EGL_NO_SURFACE,EGL_NO_SURFACE,EGL_NO_CONTEXT);
        destroy_target(&s.map);
        if(s.context!=EGL_NO_CONTEXT)eglDestroyContext(s.egl,s.context);
        eglTerminate(s.egl);
    }
    if(s.application)ivi_application_destroy(s.application);
    if(s.compositor)wl_compositor_destroy(s.compositor);
    if(s.registry)wl_registry_destroy(s.registry);
    if(s.display)wl_display_disconnect(s.display);
    memset(&s,0,sizeof(s));
}
