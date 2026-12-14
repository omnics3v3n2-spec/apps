const brailleMap = {
  a:'⠁',b:'⠃',c:'⠉',d:'⠙',e:'⠑',f:'⠋',g:'⠛',h:'⠓',i:'⠊',j:'⠚',
  k:'⠅',l:'⠇',m:'⠍',n:'⠝',o:'⠕',p:'⠏',q:'⠟',r:'⠗',s:'⠎',t:'⠞',
  u:'⠥',v:'⠧',w:'⠺',x:'⠭',y:'⠽',z:'⠵',' ':'⠀'
};
const toBraille = s => [...s.toLowerCase()].map(c => brailleMap[c] || c).join('');
// Example: toBraille('deltaglyph') -> "⠙⠑⠇⠞⠁⠛⠇⠽⠏⠓"