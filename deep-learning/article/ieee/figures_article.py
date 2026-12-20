# Figures de l article IEEE (anglais) a partir des resultats du depot. Lancer depuis la racine du depot apres avoir adapte U.
import pandas as pd, numpy as np, matplotlib
matplotlib.use('Agg'); import matplotlib.pyplot as plt
plt.rcParams.update({'font.size':7,'font.family':'serif','axes.spines.top':False,'axes.spines.right':False,'axes.linewidth':0.6,'pdf.fonttype':42})
U='./'
ORDER=['segformer','unetpp','deeplabv3plus','unet','attention_unet','cnn_simple']
NAME={'segformer':'SegFormer','unetpp':'U-Net++','deeplabv3plus':'DeepLabV3+','unet':'U-Net','attention_unet':'Attn U-Net','cnn_simple':'Simple CNN','otsu':'Otsu'}
COL={'segformer':'#0072B2','unetpp':'#E69F00','deeplabv3plus':'#009E73','unet':'#CC79A7','attention_unet':'#56B4E9','cnn_simple':'#7f7f7f'}
DS={'busi':'BUSI','kvasir':'Kvasir-SEG'}
W=3.45
# A: per-image Dice distribution
d=pd.read_csv(U+'outputs/v2/resultats_test_par_image.csv')
fig,axs=plt.subplots(1,2,figsize=(W,2.3),sharey=True)
rng=np.random.default_rng(0)
for ax,ds in zip(axs,['busi','kvasir']):
    for k,m in enumerate(ORDER):
        x=d[(d.dataset==ds)&(d.modele==m)].groupby('id').dice.mean().values
        parts=ax.violinplot(x,positions=[k],widths=0.8,showextrema=False)
        for b in parts['bodies']: b.set_facecolor(COL[m]); b.set_alpha(0.35); b.set_edgecolor('none')
        g=pd.read_csv(U+('splits.csv' if ds=='busi' else 'splits_kvasir.csv')); g=g[g.split=='test']; gm=dict(zip(g.id.astype(str),g.groupe))
        xs=d[(d.dataset==ds)&(d.modele==m)].groupby('id').dice.mean(); gg=pd.DataFrame({'v':xs.values,'g':[gm[i] for i in xs.index.astype(str)]}).groupby('g').v.agg(['sum','count'])
        idx=rng.integers(0,len(gg),size=(10000,len(gg))); bs=gg['sum'].values[idx].sum(1)/gg['count'].values[idx].sum(1)
        lo,hi=np.percentile(bs,[2.5,97.5])
        ax.errorbar(k,x.mean(),yerr=[[x.mean()-lo],[hi-x.mean()]],fmt='o',ms=3,color=COL[m],ecolor='black',elinewidth=0.7,capsize=1.5)
    ax.set_xticks(range(len(ORDER))); ax.set_xticklabels([NAME[m] for m in ORDER],rotation=40,ha='right',fontsize=6)
    ax.set_title(DS[ds],fontsize=7.5); ax.set_ylim(0,1.02); ax.grid(axis='y',lw=0.3,alpha=0.5)
axs[0].set_ylabel('Per-image test Dice')
fig.tight_layout(pad=0.3); fig.savefig('figures/fig_dice_distribution.pdf'); plt.close()
# B: ablation ladder
ab={'busi':[(0.689,0.017),(0.688,0.028),(0.647,0.027),(0.740,0.018),(0.604,0.025),(0.781,0.026)],
    'kvasir':[(0.794,0.005),(0.770,0.034),(0.757,0.028),(0.891,0.007),(0.775,0.005),(0.916,0.005)]}
labs=['A\nsimple CNN','B\nno skip','C\nU-Net','D\nU-Net','E\nSeg-\nFormer','F\nSeg-\nFormer']
pre=[False,False,False,True,False,True]
fig,ax=plt.subplots(figsize=(W,2.1))
x=np.arange(6); w=0.38
for j,(ds,c) in enumerate([('busi','#0072B2'),('kvasir','#E69F00')]):
    v=np.array(ab[ds])
    bars=ax.bar(x+(j-0.5)*w,v[:,0],w,yerr=v[:,1],color=c,ecolor='black',error_kw=dict(lw=0.6,capsize=1.5),label=DS[ds])
    for b,p in zip(bars,pre):
        if not p: b.set_hatch('////'); b.set_edgecolor('white'); b.set_linewidth(0)
ax.set_xticks(x); ax.set_xticklabels(labs,fontsize=6); ax.set_ylim(0.5,0.98); ax.set_ylabel('Test Dice (mean ± s.d., 5 seeds)')
ax.grid(axis='y',lw=0.3,alpha=0.5)
from matplotlib.patches import Patch
ax.legend(handles=[Patch(color='#0072B2',label='BUSI'),Patch(color='#E69F00',label='Kvasir-SEG'),Patch(facecolor='#bbbbbb',hatch='////',edgecolor='white',label='from scratch')],frameon=False,ncol=3,loc='upper left',fontsize=6)
fig.tight_layout(pad=0.3); fig.savefig('figures/fig_ablation_ladder.pdf'); plt.close()
# C: validation curves seed 0
fig,axs=plt.subplots(1,2,figsize=(W,1.9),sharey=True)
for ax,ds in zip(axs,['busi','kvasir']):
    for m in ORDER:
        h=pd.read_csv(f'{U}runs/{ds}/{m}/graine0/historique.csv')
        ax.plot(h.epoque,h.dice_val,color=COL[m],lw=0.9,label=NAME[m])
        b=h.dice_val.idxmax(); ax.plot(h.epoque[b],h.dice_val[b],'o',ms=2.5,color=COL[m])
    ax.set_title(DS[ds],fontsize=7.5); ax.set_xlabel('Epoch'); ax.grid(lw=0.3,alpha=0.5); ax.set_ylim(0.3,0.95)
axs[0].set_ylabel('Validation Dice')
h,l=axs[0].get_legend_handles_labels()
leg=fig.legend(h,l,ncol=3,frameon=False,loc='lower center',fontsize=6)
for ln in leg.get_lines(): ln.set_linewidth(2)
fig.tight_layout(pad=0.3,rect=(0,0.17,1,1)); fig.savefig('figures/fig_learning_curves.pdf'); plt.close()
# D: data volume
vol={'busi':{'U-Net':[(0.707,0.039),(0.711,0.046),(0.748,0.020)],'U-Net++':[(0.658,0.027),(0.685,0.025),(0.756,0.031)],'n':[135,269,537]},
     'kvasir':{'U-Net':[(0.851,0.012),(0.872,0.000),(0.890,0.009)],'U-Net++':[(0.850,0.004),(0.870,0.006),(0.890,0.007)],'n':[177,351,701]}}
fig,axs=plt.subplots(1,2,figsize=(W,1.7))
for ax,ds in zip(axs,['busi','kvasir']):
    for mm,c in [('U-Net',COL['unet']),('U-Net++',COL['unetpp'])]:
        v=np.array(vol[ds][mm]); ax.errorbar(vol[ds]['n'],v[:,0],yerr=v[:,1],marker='o',ms=3,lw=1,capsize=1.5,color=c,label=mm)
    ax.set_title(DS[ds],fontsize=7.5); ax.set_xlabel('Training images'); ax.grid(lw=0.3,alpha=0.5)
axs[0].set_ylabel('Test Dice (3 seeds)'); axs[0].legend(frameon=False,fontsize=6)
fig.tight_layout(pad=0.3); fig.savefig('figures/fig_volume.pdf'); plt.close()
