-- Lettering for the two headings the description kit does not have yet, in Timber's kit style.
--   aseprite -b --script dev/readme-v2/titles.lua
local WS = "/home/emppu/Projects/Minecraft Datapacks/"
dofile(WS .. ".claude/skills/pack-icon-animation/assets/pixel_art.lua")
local OUT = WS .. "mods/Timber/dev/readme-v2/titles/timber/"
local style = { bands = { "#F2FFC0", "#C3EA6C", "#C3EA6C", "#C3EA6C", "#8ED14E", "#8ED14E", "#8ED14E", "#5BB23E", "#5BB23E", "#5BB23E" },
  extrude = { "#236B33", "#17492D" }, outline = "#1B1530" }
PA.title_sprite(OUT .. "title_extras", "EXTRAS", style)
PA.title_sprite(OUT .. "title_server-friendly", "SERVER FRIENDLY", style)
