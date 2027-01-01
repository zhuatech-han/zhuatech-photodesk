CREATE TABLE account (
 id int primary key auto_increment, login varchar(32) unique not null,label varchar(48) not null, passhash varchar(100) not null, kind varchar(12) not null,
 balance bigint not null default 0, points int default 0, passes int default 0, scopeid int default 0,shop int default 0,workdays varchar(7) default '1234567',daymax int default 10,parallelmax int default 1, exempt int default 0,
 blocked int default 0, enabled int default 1, deposit bigint default 0, revision int default 1, created datetime not null,
 check(balance>=0 and points>=0 and passes>=0)
);
CREATE TABLE policy (id int primary key, days int, todayok int, weekdays varchar(7), daily int,weekly int,minutes int, pending int, approval int, cardonly int, charge varchar(10),deposit bigint, cancelmin int, refund int, fixedback bigint,penalty int, revision int default 1);
INSERT INTO policy VALUES(1,14,1,'1234567',3,12,15,1,0,0,'项目',0,60,100,0,0,1);
CREATE TABLE zone (id int primary key auto_increment,area varchar(40) unique not null,fee bigint,enabled int,revision int default 1);
CREATE TABLE service (id int primary key auto_increment,title varchar(40) unique not null,category varchar(24),stage varchar(4),shots int,daycap int,prompt varchar(30),variants varchar(120),price bigint,deposit bigint,duration int,opening varchar(5),closing varchar(5),weekdays varchar(7),capacity int,weekend int,question varchar(40),mandatory int,charsmax int,instructions varchar(200),enabled int,revision int default 1);
CREATE TABLE shift (id int primary key auto_increment,worker int,project int,zoneid int,weekdays varchar(7),opening varchar(5),closing varchar(5),enabled int,revision int default 1,foreign key(worker) references account(id),foreign key(project) references service(id),foreign key(zoneid) references zone(id));
CREATE TABLE pause_slot (id int primary key auto_increment,project int,worker int,day date,opening varchar(5),closing varchar(5),revision int default 1,index(day));
CREATE TABLE booking (id int primary key auto_increment,customer int,worker int,project int,zoneid int,day date,opening varchar(5),closing varchar(5),
 title varchar(40),area varchar(40),price bigint,fee bigint,total bigint,deposit bigint,paid bigint default 0,returned bigint default 0,usedpoints int default 0,usedpass int default 0,
 contact varchar(24),phone varchar(16),preference varchar(160),stage varchar(4),shots int,question varchar(40),memo varchar(200),state varchar(16),code varchar(32) unique,actor int,approval int,cancelmin int,refund int,fixedback bigint,created datetime,updated datetime,expires datetime,reminded int default 0,revision int default 1,
 index(worker,day,state),index(project,day,state),index(customer,day),index(state,expires),foreign key(customer) references account(id),foreign key(worker) references account(id));
CREATE TABLE feedback (id int primary key auto_increment,booking int unique,stars int,skill int,commentary varchar(200),liked int,reply varchar(200),hidden int default 0,revision int default 1,created datetime);
CREATE TABLE ledger (id int primary key auto_increment,customer int,actor int,operation varchar(16),delta bigint,balance bigint,points int,passes int,cash bigint,booking int,created datetime,memo varchar(80),unique(booking,operation));
CREATE TABLE watch (customer int,project int,zoneid int,worker int,day date,opening varchar(5),primary key(customer,project,zoneid,worker,day,opening));
CREATE TABLE notice (id int primary key auto_increment,recipient int,content varchar(240),created datetime,index(recipient,id));
CREATE TABLE audit (id int primary key auto_increment,actor varchar(32),event varchar(32),target varchar(128),result varchar(12),created datetime);
CREATE TABLE request_log (token varchar(48) primary key, actor int, fingerprint varchar(64), ref int);

CREATE TABLE segment (id int primary key auto_increment,project int,weekdays varchar(7),opening varchar(5),closing varchar(5),capacity int,weekend int,enabled int,revision int default 1,foreign key(project) references service(id));
CREATE TABLE sample (id int primary key auto_increment,project int,purpose varchar(12),caption varchar(50),imagebytes mediumblob,enabled int,revision int default 1,foreign key(project) references service(id));
