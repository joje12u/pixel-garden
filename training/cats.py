import json, re, numpy as np, collections
obj = json.load(open('data/atlas/objects.json')); split = np.load('data/atlas/split.npy')
def has(s, words): return any(re.search(r'\b' + w + r's?\b', s) for w in words)
FL = 'flower rose tulip sunflower daisy lily orchid lotus blossom poppy lavender cornflower dandelion iris violet peony marigold daffodil hibiscus carnation jasmine magnolia lilac bluebell chrysanthemum petunia snapdragon begonia camellia gardenia hyacinth zinnia aster dahlia geranium bouquet wildflower bloom'.split()
TR = 'tree sapling oak pine birch willow maple palm bonsai cypress elm aspen poplar redwood sequoia spruce cedar baobab acacia'.split()
PL = 'plant cactus fern succulent herb leaf leaves vine bush shrub moss grass seedling sprout clover bamboo ivy reed aloe agave weed sprig hedge'.split()
MU = 'mushroom toadstool fungus'.split()
BAD = 'shears log pizza skewer slice quartz blower frog rake house treehouse topper stump branch monster deer wand brooch ring basket pouch jar pot cruet motherboard root dress tea perfume soap shield sword staff necklace hat crown lamp coin crystal'.split()
cat = np.full(len(obj), 4, np.int8)
cnt = collections.Counter()
for i, s in enumerate(obj):
    s = s.lower()
    if has(s, BAD) and not has(s, ['flower pot', 'potted']): continue
    if has(s, MU): c = 3
    elif has(s, FL): c = 0
    elif has(s, TR): c = 1
    elif has(s, PL) or 'potted' in s: c = 2
    else: continue
    cat[i] = c; cnt[c] += 1
np.save('cat.npy', cat); print(cnt, len(obj))
for c in range(4):
    ss = collections.Counter(obj[i] for i in np.where(cat == c)[0][:200000]); print(c, ss.most_common(25))
