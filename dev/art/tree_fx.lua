-- Dust, splash and wake where a felled tree comes down. Binary alpha, flat tones, one PNG per frame.
-- Grown from Snappy Blocks' dust (dev/art/dust/dust.lua: lit lumps) and Finishing Touches' splash ring (dev/art/splash.lua).
-- Run from the mod folder: aseprite --batch --script dev/art/tree_fx.lua
local OUT = "src/main/resources/assets/vanilla_timber/textures/particle/"
local SRC = "dev/art/"
local function rgb(r, g, b) return app.pixelColor.rgba(r, g, b, 255) end
-- neutral: the game multiplies the ground's colour in
local DUST = {rgb(255,255,255), rgb(236,233,226), rgb(210,205,194), rgb(181,174,161)}
local WATER = {rgb(255,255,255), rgb(214,238,250), rgb(156,203,234), rgb(95,155,208)}
local seed = 1
local function rnd() seed = (seed * 1103515245 + 12345) % 2147483648; return seed / 2147483648 end

-- union of lumps {x, y, r} minus holes; every pixel is lit by the lump it sits deepest in, from the top left
local function cloud(img, size, lumps, holes, pal)
  for y = 0, size - 1 do for x = 0, size - 1 do
    local px, py, best, lump = x + 0.5, y + 0.5, 0, nil
    for _, l in ipairs(lumps) do
      local depth = l[3] - math.sqrt((px - l[1])^2 + (py - l[2])^2)
      if depth > best then best, lump = depth, l end
    end
    for _, h in ipairs(holes) do if math.sqrt((px - h[1])^2 + (py - h[2])^2) < h[3] then lump = nil end end
    if lump then
      local lit = -((px - lump[1]) * 0.4 + (py - lump[2]) * 0.9) / lump[3]
      img:drawPixel(x, y, pal[lit > 0.42 and 1 or lit > -0.12 and 2 or lit > -0.58 and 3 or 4])
    end
  end end
end

local rows = {}
local function anim(name, src, size, n, paint)
  local spr = Sprite(size, size, ColorMode.RGB)
  for i = 2, n do spr:newEmptyFrame(i) end
  local strip = {size = size, frames = {}}
  for i = 0, n - 1 do
    local img = Image(size, size, ColorMode.RGB)
    paint(img, i / (n - 1), i)
    img:saveAs(OUT .. name .. "_" .. i .. ".png")
    spr:newCel(spr.layers[1], i + 1, img)
    spr.frames[i + 1].duration = 0.05
    strip.frames[i + 1] = img
  end
  spr:saveAs(SRC .. src .. ".aseprite")
  spr:close()
  rows[#rows + 1] = strip
end

-- a billow on the ground: lumps roll outward from the middle and swell, holes open between them, crumbs are left
local function billow(size, count, sd)
  seed = sd
  local L, H = {}, {}
  for i = 1, count do
    local side = (i - 1) / (count - 1) * 2 - 1
    L[i] = {x = side * 0.36 + (rnd() - 0.5) * 0.06, y = (1 - side * side) * 0.30 * (0.7 + rnd() * 0.5) + 0.06, r = 0.15 + (1 - math.abs(side)) * 0.07 + rnd() * 0.03, k = rnd()}
  end
  for i = 1, count do H[i] = {x = (rnd() - 0.5) * 0.66, y = 0.05 + rnd() * 0.34, r = 0.10 + rnd() * 0.07, k = rnd() * 0.25} end
  return function(img, t)
    local out = 1 - (1 - t)^3
    local lumps, holes = {}, {}
    for _, l in ipairs(L) do
      local grow = math.min(1, 0.45 + t * 3.2)
      local die = math.max(0, (t - 0.28 - l.k * 0.12) / 0.62)
      local r = l.r * grow * (1 - die ^ 0.8) * size
      if r > 0.7 then lumps[#lumps + 1] = {size * (0.5 + l.x * (0.4 + 0.75 * out)), size * (0.94 - l.y * (0.35 + 0.95 * out)), r} end
    end
    for _, h in ipairs(H) do
      local o = math.max(0, math.min(1, (t - 0.24 - h.k) / 0.4))
      if o > 0 then holes[#holes + 1] = {size * (0.5 + h.x), size * (0.94 - h.y * 1.2), h.r * o * size} end
    end
    cloud(img, size, lumps, holes, DUST)
  end
end
anim("dust", "tree_dust", 32, 12, billow(32, 7, 11))
anim("dust_small", "tree_dust_small", 16, 10, billow(16, 4, 5))

-- water thrown up: jets of lumps on ballistic arcs; one stout crown at first, then drops falling back
seed = 29
local jets = {}
for i = 1, 7 do
  local side = (i - 4) / 3
  jets[i] = {vx = side * 15 + (rnd() - 0.5) * 3, vy = 62 - math.abs(side) * 20 + rnd() * 10, r = 3.6 - math.abs(side) * 0.9 + rnd() * 0.5}
end
anim("splash", "tree_splash", 32, 12, function(img, t)
  local lumps = {}
  local T = 0.12 + t * 0.95
  for _, j in ipairs(jets) do
    for d = 0, 5 do
      local s = 1 - d * 0.17
      local x, y = 16 + j.vx * s * T, 32 - (j.vy * s * T - 0.5 * 122 * T * T)
      local r = j.r * (1 - d * 0.02) * (1 - t * (d % 2 == 0 and 0.62 or 1.15))
      if r > 0.75 and y < 33 then lumps[#lumps + 1] = {x, y, r} end
    end
  end
  -- the boil at the foot
  local b = 1 - t * 1.6
  if b > 0 then for i = -2, 2 do lumps[#lumps + 1] = {16 + i * (3.2 + t * 6), 31.5, 3.6 * b} end end
  cloud(img, 32, lumps, {}, WATER)
end)

-- the wake: a foam ring flat on the water, from above (Finishing Touches' ring with real blues baked in)
seed = 23
local lobes, gaps, bits = {}, {}, {}
for i = 1, 7 do lobes[i] = {a = rnd() * 6.28, k = math.floor(1 + rnd() * 4), w = rnd() * 0.045} end
for i = 1, 11 do gaps[i] = {a = rnd() * 6.28, w = 0.10 + rnd() * 0.24, k = rnd()} end
for i = 1, 14 do bits[i] = {a = rnd() * 6.28, d = 0.35 + rnd() * 0.45, r = 1 + rnd() * 1.3, k = rnd()} end
anim("wake", "tree_wake", 64, 14, function(img, t)
  local R = 6 + 22 * (1 - (1 - t)^2.2)
  local band = 5.2 * (1 - 0.8 * t) + 0.5
  local open = math.min(1, math.max(0, t - 0.12) * 1.5)
  for y = 0, 63 do for x = 0, 63 do
    local dx, dy = x + 0.5 - 32, y + 0.5 - 32
    local d, a = math.sqrt(dx * dx + dy * dy), math.atan(dy, dx)
    local w = 1
    for _, l in ipairs(lobes) do w = w + l.w * math.cos(l.k * a + l.a) end
    local c
    for _, b in ipairs(bits) do
      if t > 0.2 and b.k > (t - 0.2) / 0.75 then
        local q = math.sqrt((dx - math.cos(b.a) * b.d * R)^2 + (dy - math.sin(b.a) * b.d * R)^2)
        if q < b.r then c = t < 0.5 and WATER[2] or WATER[3] end
      end
    end
    local e = band * 0.5 + 0.6 - math.abs(d - R * w)
    if e > 0 then
      local torn = false
      for _, g in ipairs(gaps) do
        if g.k < open and math.abs((a - g.a + math.pi) % (2 * math.pi) - math.pi) < g.w * (0.5 + open) then torn = true end
      end
      if not torn then
        local deep = e / (band * 0.5 + 0.6)
        c = t < 0.45 and (deep > 0.4 and WATER[1] or d > R * w and WATER[2] or WATER[3]) or t < 0.75 and (deep > 0.5 and WATER[2] or WATER[3]) or WATER[3]
      end
    end
    if c and d < 31.5 then img:drawPixel(x, y, c) end
  end end
end)

local W, H = 0, 0
for _, r in ipairs(rows) do W = math.max(W, #r.frames * (r.size + 2)); H = H + r.size + 2 end
local sheet = Sprite(W, H, ColorMode.RGB)
local im = Image(W, H, ColorMode.RGB)
im:clear(rgb(86, 104, 92))
local y = 0
for _, r in ipairs(rows) do
  for i, f in ipairs(r.frames) do im:drawImage(f, Point((i - 1) * (r.size + 2), y)) end
  y = y + r.size + 2
end
sheet.cels[1].image = im
sheet:resize(W * 2, H * 2)
sheet:saveCopyAs(SRC .. "tree_fx_sheet.png")
sheet:close()
print("ok")
