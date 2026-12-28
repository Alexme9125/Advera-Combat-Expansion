#!/usr/bin/env python3
"""Synthesize and encode the original mono energy-blade effects. Requires ffmpeg with libvorbis."""
from array import array
from math import exp, pi, sin, tanh
from pathlib import Path
import os
import random
import subprocess
import sys

ROOT = Path(__file__).resolve().parents[1] / 'src/shared/src/main/resources/assets/aif/sounds/saber'
HZ = 48000
TAU = 2 * pi
# Duration, oscillator speed before and after contact, spark decay, crack intensity and output gain.
SHAPES = {
    'hit':     (.51, 156, 92, .12, .81, .84),
    'guard':   (.58, 156, 107, .132, .83, .78),
    'fold':    (.415, 152, 50, .075, .12, .69),
    'thrust':  (.53,  62, 117, .096, .81, .84),
    'bind':    (.34, 113, 108, .135, .30, .48),
    'release': (.58, 184, 83, .127, .74, .80),
}


def render(kind, variant):
    seconds, high, low, decay, crack, peak = SHAPES[kind]
    rng = random.Random(91481 + variant * 97 + sum(map(ord, kind)))
    parry = kind == 'guard'
    ignite = kind == 'thrust'
    motor = kind in ('fold', 'bind')
    speed = [1.0, .945, 1.1][variant-1] * rng.uniform(.985, 1.015)
    turns = p = q = live = air = hiss = bump = previous = 0.
    track = []
    # Steep, irregular discharge transients feed both a low midrange arc and a high sizzle.
    sparks = 0.
    whine = wobble = lo = band = 0.
    # Short, unequal air paths give the discharge its metallic comb without a bell sample.
    cavity = [0.] * (72 + variant*5)
    width = len(cavity)
    length = round(seconds * HZ)
    for n in range(length):
        t = n / HZ
        tau = .115 if motor else .062 if ignite else .044
        pitch = (low + (high - low) * exp(-t / tau)) * speed
        if kind in ('hit', 'release'):
            pitch = (low+12 + (high-low)*.57 * exp(-((t-.093)/.077)**2))*speed
        if kind=='fold':
            pitch = (high-(high-low)*min(t/.33,1)**.75)*speed
        if parry:
            pitch = (low+35*exp(-t/.14)+14*sin(89*t)*exp(-t/.054))*speed
        white = rng.uniform(-1, 1)
        bump += .008 * (white - bump)
        air += .132 * (white - air)
        hiss += .56 * (white - hiss)
        if rng.random() < (.005 if parry else .0026) * exp(-t / (1.35 * decay)):
            sparks = rng.uniform(.3, 1)
        sparks *= .984
        pitch *= 1 + .17 * bump + .03 * sin(77 * t)
        turns += TAU * pitch / HZ
        p += TAU * (pitch * 1.022 + 2.4) / HZ
        q += TAU * (pitch * .498 + .84) / HZ
        # Two drifting motors, a subharmonic and a saturated field buzz. No sampled material.
        field = (.77 * sin(turns + .23 * sin(p * 2)) + .56 * sin(p * 2 - .48)
                 + .31 * sin(q * 5) + .27 * sin(turns * 3.97) + .14 * sin(p * 7.04))
        core = tanh(1.37 * field) * (.86 + .14 * sin(132 * t))
        blade = core * exp(-t / (.19 if motor else .145)) * (.86 if motor else .47 if parry else .78)
        # The low body of a cut travels downwards very quickly. A clash has a weaker low end.
        thud = sin(TAU * (50 * t + 2.75 * (1-exp(-t/.017)))) * exp(-t/.050)
        body = (.07 if motor else .31 if parry else .35) * thud
        # A moving narrow resonance in filtered noise, with a noisy upper harmonic at contact.
        centre = 980 + 1760 * exp(-t/.030) if parry else 520 + 680*exp(-t/.061)
        centre += 100*sin(131*t + 4*sin(64*t) + variant)
        freq = 2 * sin(pi * centre * (1 + .28 * bump) / HZ)
        previous += freq * live
        live += freq * (white - previous - (.32 if parry else .37) * live)
        arc = (.64 * live + .92 * (hiss - air) + 1.37 * (air - bump))
        arc *= .85 + .19 * sin(turns * 2 + bump) + sparks * 1.33
        spray = arc * crack * exp(-t / decay)
        flash = (white - air) * crack * exp(-t / .010) * (.85 if parry else .46)
        if parry:
            # Brief double arc as the surfaces catch, followed by an irregular sputter.
            sweep = sin(11740*t + 8*sin(1644*t) + 3*sin(2411*t) + 16*bump)
            spray += (.37 * sweep + .39 * live) * exp(-t/.094)
            if t > .038:
                spray += (.45 * (white - air) + .48 * live) * exp(-(t-.038) / .034)
        if ignite or kind == 'release':
            spray += .36 * (air * 2.5 + live) * exp(-((t-.052)/.042)**2)
        if motor:
            blade += (.22 * sin(3.04 * turns) + .42 * air) * exp(-t/.16)
        # Fine tangential arcs ride the buzz as it recedes. Slower decay on a glancing cut.
        rasp = tanh(2 * sin(turns*4 + sin(turns*2.5) + 9*bump) + 2.3*air)
        if not parry:
            blade += (.20 if motor else .36) * rasp * exp(-t / .152)
        else:
            spray += .66 * (sparks + .25) * (white-air) * exp(-t/.151)
            blade += .20 * rasp * exp(-t/.118)
        if kind in ('hit','release'):
            spray += .48*(white-air + .5*live)*exp(-((t-.035)/.026)**2)
        if kind=='bind':
            spray += .4*live*(.7+sin(93*t)) * exp(-t/.099)
        # Let the low rotating field and its much brighter interference band drift apart.
        whine += TAU * (pitch*6.42 + 38*sin(58*t)) / HZ
        wobble += TAU * pitch * 1.91 / HZ
        electricity = sin(whine + 2.6*sin(wobble) + 4.2*bump)
        edges = tanh(2.8*(sin(q*3.35 + .59*sin(q*4.03)) + .74*sin(p*3.07 + .55*electricity)))
        # A second, gliding air resonance leaves a thin whistling tail after the broadband crack.
        r = 2*sin(pi*(1.0+0.18*bump)*(pitch*8.34+352)/HZ)
        lo += r*band
        band += r*(white-lo-.106*band)
        x = n % width
        echo = cavity[x]
        cavity[x] = air-.58*white+echo*.87
        drift = (.31*edges+.14*electricity+.18*band)*exp(-t/.153)
        if kind=='fold':
            # Slow, audible spin-down before the thrust.
            drift += (.26*edges+.12*band+.15*electricity)*exp(-((t-.097)/.099)**2)
            dry=.35*blade + .90*drift + spray
        elif kind=='bind':
            dry=(.23*blade+.61*drift+.44*spray+.21*echo*exp(-t/.13))*min(1,t/.055)
        elif parry:
            dry=.36*blade + .23*body + .77*spray + flash + .66*drift
            dry += (.49*echo + .21*electricity)*(.60+.62*sparks)*exp(-t/.16)
        else:
            slice_env = exp(-((t-.074)/.113)**2)
            if ignite:
                slice_env = min(1,t/.058)*exp(-t/.215)
                drift += .27*electricity*slice_env
            dry = .48*blade+.48*body+.83*spray+.83*flash+.66*drift
            dry += (.17*band+.32*echo+.16*edges)*slice_env
        # Several irregular micro-arcs extend the initial contact into an electrical tear.
        if not motor:
            chop = abs(sin(TAU*83*t + 2.2*sin(311*t)))**4
            energy = (.32 + .49*chop + 1.18*sparks)*exp(-t/(.14 if parry else .096))
            hot = (white - air)*.94 + .5*live + .49*echo + .24*electricity
            dry = .72*dry + (1.12 if parry else .88)*energy*hot
        if parry:
            dry += .16*sin(TAU*2462*speed*t+1.1*sin(315*t))*exp(-t/.146)
            dry += .10*sin(TAU*1917*speed*t+1.8*sin(246*t))*exp(-t/.115)
        if not motor and not parry:
            dry += (.48*live+.67*air+.57*(white-air)+.45*echo)*exp(-t/.101)
        dry=tanh(.94*dry)
        attack = .026 if motor else .010 if ignite else .0011
        envelope = min(1, t/attack) * min(1, (seconds-t)/.072)**2
        track.append(dry * envelope)
    # Short diffuse reflections. Leave the longer spatial tail to the game's own audio engine.
    wet = list(track)
    for ms, gain in ((11,.095), (19,-.071), (32,.059), (51,.042), (76,-.031), (101,.018)):
        lag = int((ms + rng.random()) * HZ / 1000)
        for i in range(lag, length):
            wet[i] += gain * track[i-lag]
    scale = peak * 32767 / max(map(abs, wet))
    raw = array('h', (round(scale * x * min(1, (length-i)/480)) for i, x in enumerate(wet)))
    if sys.byteorder == 'big':
        raw.byteswap()
    return raw.tobytes()


if __name__ == '__main__':
    ROOT.mkdir(parents=True, exist_ok=True)
    for voicing in SHAPES:
        varied = voicing in ('hit', 'guard')
        for i in range(1, 4 if varied else 2):
            name = f'{voicing}{i}' if varied else voicing
            subprocess.run([os.getenv('FFMPEG', 'ffmpeg'), '-loglevel','error','-nostdin','-y',
                            '-f','s16le','-ac','1','-ar',str(HZ), '-i','-',
                            '-map_metadata','-1','-c:a','libvorbis','-q:a','7','-fflags','+bitexact',
                            str(ROOT/(name+'.ogg'))], input=render(voicing,i), check=True)
