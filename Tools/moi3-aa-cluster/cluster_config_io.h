#ifndef CLUSTER_CONFIG_IO_H
#define CLUSTER_CONFIG_IO_H
#include "cluster_config.h"
#include <stdio.h>
#include <string.h>
#include <errno.h>
/* 0 valid, 1 absent, -1 invalid/read failure. No partial updates. */
static inline int cluster_config_load(const char *path,struct cluster_config *config) {
    FILE *file=fopen(path,"rb");if(!file)return errno==ENOENT?1:-1;
    char text[1025];size_t n=fread(text,1,sizeof(text)-1,file);
    int complete=!ferror(file) && n<sizeof(text)-1;fclose(file);text[n]=0;
    if(!complete || memchr(text,0,n))return -1;
    return cluster_config_parse(text,config);
}
#endif
