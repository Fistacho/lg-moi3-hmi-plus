"""Firmware identification and launcher adaptation; Python 2.7/3 stdlib only."""
from __future__ import print_function
import glob
import hashlib
import os
import re

REFERENCE_MAIN='/vw/hmi/jar/MIBHMI-STD-H42.325.153-bin.jar'
FACTORY='$JVM $VMOPTIONS -Xbootclasspath/a:$BOOTCLASSPATH de.vw.mib.MIBMain'
BOOT_HEALTH_BEGIN='# BEGIN HMI+ startup recovery\n'
BOOT_HEALTH_END='# END HMI+ startup recovery\n'
ARCHIVE_FLAGS=('LookupCacheFile=', 'PreloadClassListFile=', '+CompressedSharedSpaces',
               'CompressedSharedArchiveFile=', '+EnableSharedLookupCache',
               '+PrecompilePreloadedClasses', 'PrecompiledMethodsLimit=', '-ValidateCPEntryTable')


def identify(paths):
    candidates=[]
    for path in paths:
        match=re.match(r'^MIBHMI-STD-(H[0-9]+\.[0-9]+\.[0-9]+)-bin\.jar$',os.path.basename(path))
        if match and os.path.isfile(path) and not os.path.islink(path):
            candidates.append((path,match.group(1)))
    if len(candidates)!=1:
        raise ValueError('Expected one MOI3 STD HMI main JAR; firmware selection is ambiguous')
    return candidates[0]


def adapt(source, module_template, validation_template, main, actual, reference):
    """Keep the actual unit's environment/options; replace its one factory call."""
    if sum(line.strip()==FACTORY for line in source.splitlines())!=1:
        raise ValueError('Unrecognized factory JVM launch command; cannot adapt startup')
    if not source.startswith('#!/bin/sh\n') or 'moi3.oncar.' in source or 'HMI+ USB BOOT' in source:
        raise ValueError('Expected an unmodified factory HMI launcher')
    marker='# Discover the module folder on EVERY launch;'
    a=module_template.index(marker)
    b=module_template.index('\nfi\n',module_template.index('\nelse\n',a))+len('\nfi\n')
    module_block=module_template[a:b]
    recovery=''
    if BOOT_HEALTH_BEGIN in module_template:
        start=module_template.index(BOOT_HEALTH_BEGIN)
        end=module_template.index(BOOT_HEALTH_END,start)+len(BOOT_HEALTH_END)
        recovery=module_template[start:end]
    a=validation_template.index('set -eu\nsession=@HOME@/validation\n')
    end='echo "[HMI+ VALIDATED]"'
    b=validation_template.index(end,a)+len(end)
    validation_block=validation_template[a:b]+'\n'
    flags='-Dmoi3.oncar.experimentalTargetSha256='+actual+' -Dmoi3.oncar.referenceTargetSha256='+reference+' '
    blocks=[]
    for block in (module_block,validation_block):
        block=block.replace(REFERENCE_MAIN,main).replace('$JVM $VMOPTIONS ', '$JVM $VMOPTIONS '+flags)
        blocks.append(block)
    result=[]
    for index,block in enumerate(blocks):
        lines=[];esd=False
        for line in source.splitlines():
            active=line.strip()
            if active=='#!/bin/sh' and index==0 and recovery:
                lines.extend([line,recovery.rstrip('\n')])
                continue
            if active.startswith('VMOPTIONS=') and ('-Xpreload:on' in active or any(flag in active for flag in ARCHIVE_FLAGS)):
                continue
            if active.startswith('VMOPTIONS=') and '-Dde.audi.gem.path.esdfiles=' in active:
                line=re.sub(r'-Dde\.audi\.gem\.path\.esdfiles=[^"\s]+','-Dde.audi.gem.path.esdfiles=@HOME@/esd',line)
                esd=True
            if active==FACTORY:
                if not esd:lines.append('VMOPTIONS="$VMOPTIONS -Dde.audi.gem.path.esdfiles=@HOME@/esd"')
                lines.append(block.rstrip('\n'))
            else:lines.append(line)
        result.append('\n'.join(lines)+'\n')
    return result
