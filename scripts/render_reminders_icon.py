"""Run from repo root with blender -b -P scripts/render_reminders_icon.py.
Uses the rounded plate and softbox approach from UI-Redesign/film/开场/icon.py.
"""
import math
from pathlib import Path
import sys
import subprocess

import bpy
from mathutils import Vector

root = Path(__file__).resolve().parents[1]
out = root / ".local-research/reminders-icon"
out.mkdir(exist_ok=True, parents=True)
bpy.ops.wm.read_factory_settings(use_empty=True)
scene = bpy.context.scene
scene.render.engine = 'CYCLES'
scene.cycles.samples = 12
scene.cycles.use_denoising = True
scene.cycles.max_bounces = 4
scene.render.film_transparent = True
scene.view_settings.view_transform = 'Standard'
scene.view_settings.exposure = .65
scene.world = bpy.data.worlds.new('Studio')
scene.world.color = (.52, .54, .59)
bpy.ops.object.camera_add(location=(0, 0, 8))
scene.camera = bpy.context.object
scene.camera.data.type = 'ORTHO'
group = bpy.data.objects.new("Reminders", None)
scene.collection.objects.link(group)


def light(location, width, height, power):
    bpy.ops.object.light_add(type='AREA', location=location)
    lamp = bpy.context.object
    lamp.rotation_euler = (-Vector(location)).to_track_quat('-Z', 'Y').to_euler()
    lamp.data.shape = 'RECTANGLE'
    lamp.data.size, lamp.data.size_y = width, height
    lamp.data.energy = power


light((-3, 4, 6), 4, 3, 355)
light((5, 1, 4), 1, 6, 115)
light((-3, -3, -1), 2, 4, 110)


def material(name, rgb, roughness, coat):
    m = bpy.data.materials.new(name)
    m.use_nodes = True
    shader = m.node_tree.nodes.get("Principled BSDF")
    shader.inputs['Base Color'].default_value = (*rgb, 1)
    shader.inputs['Roughness'].default_value = roughness
    shader.inputs['Coat Weight'].default_value = coat
    shader.inputs['Coat Roughness'].default_value = .18
    return m


def finish(obj, mat, bevel):
    obj.parent = group
    obj.data.materials.append(mat)
    for face in obj.data.polygons:
        face.use_smooth = True
    edge = obj.modifiers.new('Rolled edge', 'BEVEL')
    edge.width, edge.segments = bevel, 8
    edge.use_clamp_overlap = False
    obj.modifiers.new('Flat faces', 'WEIGHTED_NORMAL')
    return obj


def plate(radius, power, extent=1):
    # Four superellipse corners with straight sides and a shallow rounded lip.
    curve = []
    for i in range(4):
        for j in range(49):
            t = j * math.pi / 96
            x = extent - radius + radius * math.cos(t)**power
            y = extent - radius + radius * math.sin(t)**power
            curve.append((x, y))
        curve = [(y, -x) for x, y in curve]
    n = len(curve)
    vertices = [(x, y, z) for z in (-.24, 0) for x, y in curve]
    faces = [(i, (i+1)%n, (i+1)%n+n, i+n) for i in range(n)]
    faces += [tuple(reversed(range(n))), tuple(range(n, 2*n))]
    mesh = bpy.data.meshes.new('Porcelain')
    mesh.from_pydata(vertices, [], faces)
    obj = bpy.data.objects.new('Tile', mesh)
    scene.collection.objects.link(obj)
    return finish(obj, white, .048)


def button(y, color):
    n = 128
    vertices = [(-.59 + r*math.cos(i*math.tau/n), y+r*math.sin(i*math.tau/n), z)
                for r,z in [(.175,0),(.175,.061),(.084,.061),(.084,0)] for i in range(n)]
    faces = []
    for k in range(3):
        for i in range(n):
            a, b = k*n+i, k*n+(i+1)%n
            faces.append((a,b,b+n,a+n))
    mesh = bpy.data.meshes.new('Ring')
    mesh.from_pydata(vertices, [], faces)
    obj = bpy.data.objects.new('Ring', mesh)
    scene.collection.objects.link(obj)
    finish(obj, material('Enamel', color, .23, .32), .018)
    bpy.ops.mesh.primitive_cube_add(location=(.255,y,.008))
    line = bpy.context.object
    line.dimensions = (1.01,.044,.038)
    bpy.ops.object.transform_apply(location=False, rotation=False, scale=True)
    finish(line, silver, .018)


def render(name, size, scale):
    scene.camera.data.ortho_scale = scale
    scene.render.resolution_x = scene.render.resolution_y = size
    scene.render.filepath = str(out / (name+'.png'))
    bpy.ops.render.render(write_still=True)


white = material('Porcelain', (.91,.91,.91), .32, .18)
silver = material('Silver', (.48,.48,.50), .48, .03)
tile = plate(.63,.82)
button(.5, (.001,.30,1))
button(0, (1,.018,.009))
button(-.5, (1,.29,.002))
cover_only = '--cover-only' in sys.argv
if not cover_only:
    render('front', 768, 2)
group.rotation_euler = (math.radians(16), math.radians(-23), math.radians(-8))
if cover_only:
    render('cover-icon', 1536, 2.6)
else:
    render('angled', 640, 2.6)
    group.rotation_euler = (0,0,0)
    tile.hide_render = True
    bpy.ops.mesh.primitive_cylinder_add(vertices=192, radius=1, depth=.24, location=(0,0,-.12))
    disc = finish(bpy.context.object,white,.042)
    group.scale = (.86,.86,1)
    disc.scale = (1/.86,1/.86,1)
    render('round', 640, 2)
    disc.hide_render = True
    group.scale = (1,1,1)
    # Keep the adaptive field white under every launcher mask. Only the short
    # contact shadows under the raised details should darken it.
    plate(.5,1,2.1)
    nodes = white.node_tree.nodes
    link = white.node_tree.links.new
    ao = nodes.new('ShaderNodeAmbientOcclusion')
    ao.inputs['Distance'].default_value = .065
    ao.samples = 16
    paper = nodes.new('ShaderNodeEmission')
    paper.inputs['Strength'].default_value = 1.02 / 2**scene.view_settings.exposure
    link(ao.outputs['Color'], paper.inputs['Color'])
    # Keep the original bounce light on the enamel and silver.
    mix = nodes.new('ShaderNodeMixShader')
    link(nodes.new('ShaderNodeLightPath').outputs['Is Camera Ray'], mix.inputs[0])
    link(nodes.get('Principled BSDF').outputs[0], mix.inputs[1])
    link(paper.outputs[0], mix.inputs[2])
    link(mix.outputs[0], nodes.get('Material Output').inputs['Surface'])
    # The launcher shows the central 72 dp of the 108 dp layer. Frame the
    # 1.525-unit artwork at 73% of the visible width, including the ring bevel.
    render('adaptive', 864, 1.525 * (108 / 72) / .73)


def export(src, dest, size):
    subprocess.run(['sips','-Z',str(size),str(out/(src+'.png')),'--out',str(root/dest)],check=True)


if not cover_only:
    res = Path('todo/src/main/res')
    for density, size in zip(('mdpi','hdpi','xhdpi','xxhdpi','xxxhdpi'),(48,72,96,144,192)):
        folder = res / ('mipmap-'+density)
        export('front',folder/'ic_launcher.png',size)
        export('round',folder/'ic_launcher_round.png',size)
    export('round','wear/src/main/res/drawable-nodpi/ic_launcher.png',256)
    export('adaptive',res/'drawable-xxxhdpi/ic_launcher_foreground.png',432)
    export('angled','docs/images/chrono/reminders.png',480)
