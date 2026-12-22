#!/usr/bin/env python3
"""Build HnScreenRecorder.apk with the "Frame rate" and "Bitrate" options.

Usage: build.py STOCK_HnScreenRecorder.apk OUTPUT.apk
"""
from pathlib import Path
import sys

from patchlib import ROOT, assemble, check_links, compile_java, disassemble, fresh, method, replace_once, repack_and_sign

APP = 'com/hihonor/screenrecorder'
OPTIONS = f'L{APP}/options'


def edit(path, header, anchor, new):
    code = path.read_text()
    start, end = method(code, header)
    path.write_text(code[:start] + replace_once(code[start:end], anchor, new) + code[end:])


def main():
    build, original = fresh(ROOT / 'build'), Path(sys.argv[1])
    tree = build / 'smali'
    disassemble(original, 'classes.dex', tree)

    context = tree / f'{APP}/r.smali'
    context.write_text(replace_once(context.read_text(), '.field private final r:Landroid/content/Context;',
                                    '.field public final r:Landroid/content/Context;'))
    page = tree / f'{APP}/activities/SettingActivity.smali'
    edit(page, '.method protected final onCreate(Landroid/os/Bundle;)V', '    return-void\n',
         f'    invoke-static {{p0}}, {OPTIONS}/OptionRows;->add(Landroid/app/Activity;)V\n\n    return-void\n')

    edit(tree / f'{APP}/ScreenRecorderApplication.smali', '.method public final onCreate()V', '    return-void\n',
         f'    invoke-static {{p0}}, {OPTIONS}/VideoPace;->reset(Landroid/content/Context;)V\n\n    return-void\n')

    video_format = tree / 'o0/w0.smali'
    header = '.method public final g(Landroid/content/Context;)Landroid/media/MediaFormat;'
    start, end = method(video_format.read_text(), header)
    registers = int(video_format.read_text()[start:end].split('.registers ')[1].split('\n')[0])
    edit(video_format, header, f'.registers {registers}\n', f'.registers {registers + 1}\n\n    move-object/from16 v{registers - 2}, p1\n')
    edit(video_format, header, '    return-object p1\n',
         f'    invoke-static {{p1, v{registers - 2}}}, {OPTIONS}/VideoPace;->configure(Landroid/media/MediaFormat;Landroid/content/Context;)V\n\n    return-object p1\n')

    worker = tree / f'{APP}/f1.smali'
    for text, call in (('start video thread', 'start'), ('end loop', 'stop')):
        code = worker.read_text()
        at = code.index(f'"{text}"')
        log = 'Lcom/hihonor/screenrecorder/util/r;->e(Ljava/lang/String;Ljava/lang/String;)V\n'
        at = code.index(log, at) + len(log)
        worker.write_text(code[:at] + f'\n    invoke-static {{}}, {OPTIONS}/VideoPace;->{call}()V\n' + code[at:])

    added = compile_java(build)
    check_links(added, (tree,), build)
    repack_and_sign(original, {'classes2.dex': added,
                               'classes.dex': assemble(tree, build / 'classes.dex')}, Path(sys.argv[2]), build)


if __name__ == '__main__':
    main()
